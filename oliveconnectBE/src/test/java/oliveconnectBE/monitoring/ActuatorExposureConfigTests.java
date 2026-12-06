package oliveconnectBE.monitoring;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import org.junit.jupiter.api.Test;

/**
 * Garde-fou de configuration (sans contexte Spring) : les endpoints Actuator exposés par HTTP restent limités
 * à health + prometheus, et le détail de santé n'est jamais affiché. Toute extension doit être une décision explicite.
 */
class ActuatorExposureConfigTests {

    private static Properties load() throws IOException {
        Properties props = new Properties();
        try (InputStream in = ActuatorExposureConfigTests.class.getResourceAsStream("/application.properties")) {
            props.load(in);
        }
        return props;
    }

    @Test
    void onlyHealthAndPrometheusAreExposed() throws IOException {
        assertEquals("health,prometheus", load().getProperty("management.endpoints.web.exposure.include"));
    }

    @Test
    void healthDetailsAreNeverShown() throws IOException {
        Properties props = load();
        assertEquals("never", props.getProperty("management.endpoint.health.show-details"));
        assertEquals("never", props.getProperty("management.endpoint.health.show-components"));
    }
}
