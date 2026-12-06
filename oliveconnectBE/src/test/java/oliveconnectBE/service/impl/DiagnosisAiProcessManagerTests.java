package oliveconnectBE.service.impl;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Durcissement du lancement du service IA (ProcessBuilder) : l'hôte d'écoute et le port sont validés AVANT tout démarrage.
 * Aucun processus n'est lancé par ces tests : un hôte valide échoue plus loin, faute d'environnement Python dans le répertoire temporaire.
 */
class DiagnosisAiProcessManagerTests {

    @TempDir
    Path aiDirectory;

    private DiagnosisAiProcessManager manager(boolean autoStart, String url, String bindHost) throws IOException {
        Files.writeString(aiDirectory.resolve("app.py"), "# test");
        return new DiagnosisAiProcessManager(autoStart, aiDirectory.toString(), "", url, bindHost, "test-key", Duration.ofSeconds(1));
    }

    @ParameterizedTest
    @ValueSource(strings = { "--reload", "-x", "127.0.0.1; rm -rf /", "127.0.0.1 --workers 99", "host\"name", "a b", "", "$(id)", "`id`" })
    void rejectsUnsafeBindHost(String host) throws IOException {
        DiagnosisAiProcessManager manager = manager(true, "http://127.0.0.1:59999", host);

        manager.startAfterBackendReady();

        String failure = manager.startupFailure();
        assertNotNull(failure, "un hôte dangereux doit être refusé : " + host);
        assertTrue(failure.contains("DIAGNOSIS_AI_BIND_HOST"), failure);
    }

    @ParameterizedTest
    @ValueSource(strings = { "127.0.0.1", "localhost", "0.0.0.0", "::1", "[::1]", "ai-service.internal" })
    void acceptsLegitimateBindHostAndFailsLaterOnMissingPython(String host) throws IOException {
        DiagnosisAiProcessManager manager = manager(true, "http://127.0.0.1:59999", host);

        manager.startAfterBackendReady();

        String failure = manager.startupFailure();
        assertNotNull(failure);
        assertTrue(failure.startsWith("Environnement Python introuvable"),
                "la validation de l'hôte doit passer, l'échec vient de l'absence de venv : " + failure);
    }

    @Test
    void rejectsOutOfRangePort() throws IOException {
        DiagnosisAiProcessManager manager = manager(true, "http://127.0.0.1:70000", "127.0.0.1");

        manager.startAfterBackendReady();

        assertNotNull(manager.startupFailure());
        assertTrue(manager.startupFailure().contains("port invalide"), manager.startupFailure());
    }

    @Test
    void doesNothingWhenAutoStartIsDisabled() throws IOException {
        DiagnosisAiProcessManager manager = manager(false, "http://127.0.0.1:59999", "--reload");

        manager.startAfterBackendReady();

        assertNull(manager.startupFailure());
    }
}
