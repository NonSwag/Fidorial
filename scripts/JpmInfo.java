import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Reads the workspace over jpm's protocol ({@code jpm api}, see jpm's docs/protocol.md): {@code project/load} for
 * the modules, {@code project/classpaths} for their classpaths, which are added to each module as
 * {@code "classpaths"}. Packages list their resolved dependencies as ids, exclusions already applied. Needs Gson:
 * scripts of modules without it at runtime declare it in the script's {@code "dependencies"}.
 */
final class JpmInfo {

    private static final String PROTOCOL_VERSION = "1.2";

    private JpmInfo() {
    }

    /**
     * The project the script runs in.
     */
    static JsonObject read() throws IOException, InterruptedException {
        return read(Path.of(System.getenv("JPM_PROJECT_DIR")));
    }

    static JsonObject read(final Path project) throws IOException, InterruptedException {
        final String exe = System.getenv("JPM_EXE");
        final Process p = new ProcessBuilder(exe != null ? exe : "jpm", "api")
                .directory(project.toFile())
                .redirectError(ProcessBuilder.Redirect.INHERIT)
                .start();
        try (OutputStream out = p.getOutputStream(); InputStream in = p.getInputStream()) {
            final String dir = project.toAbsolutePath().toString();
            final JsonObject client = new JsonObject();
            client.addProperty("name", "fidorial-scripts");
            client.addProperty("version", "1");
            final JsonObject init = new JsonObject();
            init.addProperty("protocolVersion", PROTOCOL_VERSION);
            init.add("client", client);
            call(out, in, 1, "initialize", init);

            final JsonObject load = new JsonObject();
            load.addProperty("dir", dir);
            load.addProperty("frozen", false);
            load.addProperty("sources", false);
            final JsonObject info = call(out, in, 2, "project/load", load);

            final JsonObject cp = new JsonObject();
            cp.addProperty("dir", dir);
            cp.add("modules", new JsonArray());
            final JsonObject classpaths = call(out, in, 3, "project/classpaths", cp).getAsJsonObject("modules");

            final Map<String, String> moduleJars = new LinkedHashMap<>();
            for (final JsonElement e : info.getAsJsonArray("modules")) {
                final JsonObject m = e.getAsJsonObject();
                if (m.has("jar") && !m.get("jar").isJsonNull()) {
                    moduleJars.put(m.get("name").getAsString(), m.get("jar").getAsString());
                }
            }
            for (final JsonElement e : info.getAsJsonArray("modules")) {
                final JsonObject m = e.getAsJsonObject();
                final JsonObject own = classpaths.getAsJsonObject(m.get("name").getAsString());
                if (own == null) {
                    continue;
                }
                // a workspace package's jar is the jar its module builds into
                for (final Map.Entry<String, JsonElement> c : own.entrySet()) {
                    if (!c.getValue().isJsonArray()) {
                        continue;
                    }
                    for (final JsonElement pkg : c.getValue().getAsJsonArray()) {
                        final JsonObject o = pkg.getAsJsonObject();
                        if (o.get("kind").getAsString().equals("workspace") && o.has("module")) {
                            final String jar = moduleJars.get(o.get("module").getAsString());
                            if (jar != null) {
                                o.addProperty("jar", jar);
                            }
                        }
                    }
                }
                m.add("classpaths", own);
            }

            call(out, in, 4, "shutdown", new JsonObject());
            write(out, notification("exit"));
            return info;
        } finally {
            if (!p.waitFor(10, TimeUnit.SECONDS)) {
                p.destroyForcibly();
            }
        }
    }

    private static JsonObject call(final OutputStream out, final InputStream in, final int id, final String method,
                                   final JsonObject params) throws IOException {
        final JsonObject msg = notification(method);
        msg.addProperty("id", id);
        msg.add("params", params);
        write(out, msg);
        while (true) {
            final String text = readFrame(in);
            if (text == null) {
                throw new IllegalStateException("jpm api closed the connection during " + method);
            }
            final JsonObject response = JsonParser.parseString(text).getAsJsonObject();
            if (!response.has("id") || response.get("id").isJsonNull() || response.get("id").getAsInt() != id) {
                continue; // logs and other notifications
            }
            if (response.has("error")) {
                throw new IllegalStateException("jpm api " + method + " failed: "
                        + response.getAsJsonObject("error").get("message").getAsString());
            }
            final JsonElement result = response.get("result");
            return result != null && result.isJsonObject() ? result.getAsJsonObject() : new JsonObject();
        }
    }

    private static JsonObject notification(final String method) {
        final JsonObject msg = new JsonObject();
        msg.addProperty("jsonrpc", "2.0");
        msg.addProperty("method", method);
        return msg;
    }

    private static void write(final OutputStream out, final JsonObject msg) throws IOException {
        final byte[] body = msg.toString().getBytes(StandardCharsets.UTF_8);
        out.write(("Content-Length: " + body.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    private static String readFrame(final InputStream in) throws IOException {
        int length = -1;
        while (true) {
            final ByteArrayOutputStream line = new ByteArrayOutputStream();
            int c;
            while ((c = in.read()) != -1 && c != '\n') {
                line.write(c);
            }
            if (c == -1 && line.size() == 0) {
                return null;
            }
            final String header = line.toString(StandardCharsets.US_ASCII).strip();
            if (header.isEmpty()) {
                break;
            }
            final int colon = header.indexOf(':');
            if (colon > 0 && header.substring(0, colon).trim().equalsIgnoreCase("Content-Length")) {
                length = Integer.parseInt(header.substring(colon + 1).trim());
            }
        }
        if (length < 0) {
            throw new IOException("jpm api sent a message without a Content-Length header");
        }
        final byte[] body = in.readNBytes(length);
        if (body.length < length) {
            throw new IOException("jpm api ended inside a message");
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    static JsonObject module(final JsonObject info, final String name) {
        for (final JsonElement m : info.getAsJsonArray("modules")) {
            if (m.getAsJsonObject().get("name").getAsString().equals(name)) {
                return m.getAsJsonObject();
            }
        }
        throw new IllegalStateException("no module " + name);
    }

    /**
     * The packages on some of a module's classpaths ({@code compile}, {@code processor}, {@code runtime},
     * {@code testCompile}, {@code testRuntime}), by id, in classpath order.
     */
    static Map<String, JsonObject> packages(final JsonObject module, final String... classpaths) {
        final Map<String, JsonObject> out = new LinkedHashMap<>();
        final JsonObject all = module.getAsJsonObject("classpaths");
        for (final String cp : classpaths) {
            for (final JsonElement e : all.getAsJsonArray(cp)) {
                out.putIfAbsent(e.getAsJsonObject().get("id").getAsString(), e.getAsJsonObject());
            }
        }
        return out;
    }

    /**
     * A root of a closure: a package and the exclusions declared on the dependency.
     */
    record Root(String id, Set<String> excludes) {
    }

    /**
     * The module's declared dependencies of one scope (runtime, dev, test), with their exclusions.
     */
    static List<Root> roots(final JsonObject module, final String scope) {
        final List<Root> roots = new ArrayList<>();
        for (final JsonElement e : module.getAsJsonArray("dependencies")) {
            final JsonObject d = e.getAsJsonObject();
            if (d.get("scope").getAsString().equals(scope)) {
                roots.add(new Root(d.get("key").getAsString(), strings(d.getAsJsonArray("exclude"))));
            }
        }
        return roots;
    }

    /**
     * The packages of {@code pkgs} reached from {@code roots}, in breadth-first order. jpm lists each package's
     * resolved dependencies (exclusions and scopes already applied); a root's own exclusions ({@code group:artifact},
     * {@code *} for either) still apply to everything reached through it.
     */
    static List<String> closure(final Map<String, JsonObject> pkgs, final List<Root> roots) {
        record Visit(String id, Set<String> excludes) {
        }
        final Set<String> seen = new LinkedHashSet<>();
        // a package reached again with fewer exclusions is walked again, as jpm does
        final Map<String, List<Set<String>>> walked = new LinkedHashMap<>();
        final Deque<Visit> queue = new ArrayDeque<>();
        for (final Root r : roots) {
            queue.add(new Visit(r.id(), r.excludes()));
        }
        while (!queue.isEmpty()) {
            final Visit v = queue.poll();
            final JsonObject p = pkgs.get(v.id());
            if (p == null) {
                continue;
            }
            final List<Set<String>> prior = walked.computeIfAbsent(v.id(), k -> new ArrayList<>());
            if (prior.stream().anyMatch(v.excludes()::containsAll)) {
                continue;
            }
            prior.add(v.excludes());
            seen.add(v.id());
            for (final JsonElement e : p.getAsJsonArray("dependencies")) {
                final String target = e.getAsString();
                if (!excluded(target, v.excludes())) {
                    queue.add(new Visit(target, v.excludes()));
                }
            }
        }
        return new ArrayList<>(seen);
    }

    /**
     * A package's files: its jars, or for a workspace module the jar it builds into.
     */
    static List<Path> jars(final JsonObject pkg) {
        final List<Path> out = new ArrayList<>();
        if (pkg.get("kind").getAsString().equals("workspace")) {
            if (pkg.has("jar")) {
                out.add(Path.of(pkg.get("jar").getAsString()));
            }
        } else {
            for (final JsonElement jar : pkg.getAsJsonArray("jars")) {
                out.add(Path.of(jar.getAsString()));
            }
        }
        return out;
    }

    /**
     * {@code group:artifact:version[:classifier]} of a plain Maven package; empty for workspace, Git and patched ones.
     */
    static Optional<String> coordinates(final JsonObject pkg) {
        if (!pkg.get("kind").getAsString().equals("maven")) {
            return Optional.empty();
        }
        // the id is group:artifact[:classifier]
        final String[] id = pkg.get("id").getAsString().split(":");
        return Optional.of(id[0] + ":" + id[1] + ":" + pkg.get("version").getAsString() + (id.length > 2 ? ":" + id[2] : ""));
    }

    private static Set<String> strings(final JsonArray a) {
        final Set<String> out = new LinkedHashSet<>();
        if (a != null) {
            a.forEach(x -> out.add(x.getAsString()));
        }
        return out;
    }

    private static boolean excluded(final String id, final Set<String> excludes) {
        final String[] ga = id.split(":");
        if (ga.length < 2) {
            return false;
        }
        for (final String x : excludes) {
            final int c = x.indexOf(':');
            final String g = c < 0 ? x : x.substring(0, c);
            final String a = c < 0 ? "*" : x.substring(c + 1);
            if ((g.equals("*") || g.equals(ga[0])) && (a.equals("*") || a.equals(ga[1]))) {
                return true;
            }
        }
        return false;
    }
}
