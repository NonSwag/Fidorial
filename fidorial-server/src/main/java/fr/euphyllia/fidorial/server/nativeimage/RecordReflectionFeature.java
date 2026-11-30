package fr.euphyllia.fidorial.server.nativeimage;

import org.graalvm.nativeimage.hosted.Feature;
import org.graalvm.nativeimage.hosted.RuntimeReflection;

import java.lang.reflect.RecordComponent;

/**
 * Registers the components and constructors of the Fidorial records for reflection in the native image.
 *
 * <p>{@code RecordCodec} and {@code NetworkRecordCodec} read the components of the records they encode and call their
 * canonical constructor reflectively (see {@code RecordShapes}), which a native image only allows for registered
 * classes. Registering every reachable record of the server and the API keeps that working without listing them.</p>
 */
public final class RecordReflectionFeature implements Feature {

    @Override
    public String getDescription() {
        return "Registers the Fidorial records for reflection";
    }

    @Override
    public void beforeAnalysis(final BeforeAnalysisAccess access) {
        access.registerSubtypeReachabilityHandler((_, type) -> {
            if (type.isRecord() && isFidorial(type)) {
                RuntimeReflection.register(type);
                for (final RecordComponent component : type.getRecordComponents()) {
                    RuntimeReflection.register(component.getAccessor());
                }
                RuntimeReflection.register(type.getDeclaredConstructors());
            }
        }, Record.class);
    }

    private static boolean isFidorial(final Class<?> type) {
        final String name = type.getName();
        // not fidorial-auth: it uses no record codec, and the analysis cannot resolve the javax.crypto components
        // of its records
        return name.startsWith("fr.fidorial.") || name.startsWith("fr.euphyllia.fidorial.server.");
    }
}
