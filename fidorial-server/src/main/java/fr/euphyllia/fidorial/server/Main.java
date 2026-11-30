package fr.euphyllia.fidorial.server;

import fr.euphyllia.fidorial.server.configuration.exception.InvalidConfigurationException;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;

public final class Main {

    private static final String ADVENTURE_WARN_LEGACY_FORMATTING = "net.kyori.adventure.text.warnWhenLegacyFormattingDetected";

    static {
        // warn by default when legacy formatting is detected; set before Adventure reads its properties
        if (System.getProperty(ADVENTURE_WARN_LEGACY_FORMATTING) == null) {
            System.setProperty(ADVENTURE_WARN_LEGACY_FORMATTING, "true");
        }
    }

    private static final ComponentLogger LOGGER = ComponentLogger.logger(Main.class);

    private Main() {
    }

    static void main(final String[] args) {
        try {
            final FidorialServer server = new FidorialServer();
            Runtime.getRuntime().addShutdownHook(new Thread(server::shutdown, "fidorial-shutdown"));
            server.start();
        } catch (final InvalidConfigurationException e) {
            LOGGER.error(e.getMessage());
            System.exit(1);
        } catch (final Throwable t) {
            LOGGER.error("Fidorial could not start", t);
            System.exit(1);
        }
    }
}
