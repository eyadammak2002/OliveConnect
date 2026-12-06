package oliveconnectBE.service.impl;

import oliveconnectBE.exception.DiagnosisAiUnavailableException;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.concurrent.TimeUnit;

@Component
public class DiagnosisAiProcessManager {

    private static final Logger logger = LoggerFactory.getLogger(DiagnosisAiProcessManager.class);

    /**
     * Hôte d'écoute accepté pour uvicorn : nom d'hôte ou adresse IP (v4/v6), sans espace, sans guillemet et,
     * surtout, sans « - » initial (sinon la valeur serait lue comme une option de la ligne de commande).
     */
    private static final Pattern SAFE_BIND_HOST = Pattern.compile("^(?!-)[A-Za-z0-9._:\\[\\]-]{1,253}$");

    private final boolean autoStart;
    private final Path aiDirectory;
    private final String configuredPython;
    private final String aiUrl;
    private final String bindHost;
    private final String roboflowApiKey;
    private final Duration startupTimeout;

    private volatile Process process;
    private volatile String startupFailure;

    public DiagnosisAiProcessManager(
            @Value("${app.diagnosis.auto-start:true}") boolean autoStart,
            @Value("${app.diagnosis.ai-directory:../oliveconnect-ai}") String aiDirectory,
            @Value("${app.diagnosis.ai-python:}") String configuredPython,
            @Value("${app.diagnosis.ai-url:http://127.0.0.1:8000}") String aiUrl,
            @Value("${app.diagnosis.ai-bind-host:127.0.0.1}") String bindHost,
            @Value("${ROBOFLOW_API_KEY:}") String roboflowApiKey,
            @Value("${app.diagnosis.startup-timeout:PT180S}") Duration startupTimeout) {
        this.autoStart = autoStart;
        this.aiDirectory = resolveAiDirectory(aiDirectory);
        this.configuredPython = configuredPython;
        this.aiUrl = aiUrl;
        this.bindHost = bindHost;
        this.roboflowApiKey = roboflowApiKey;
        this.startupTimeout = startupTimeout;
    }

    @EventListener(ApplicationReadyEvent.class)
    public synchronized void startAfterBackendReady() {
        if (!autoStart || isHealthy() || process != null) {
            return;
        }

        try {
            if (roboflowApiKey.isBlank()) {
                throw new IllegalStateException(
                        "ROBOFLOW_API_KEY n’est pas défini dans l’environnement ou dans le fichier .env du backend.");
            }
            URI uri = URI.create(aiUrl);
            if (!"http".equalsIgnoreCase(uri.getScheme()) || uri.getPort() < 1) {
                throw new IllegalArgumentException(
                        "DIAGNOSIS_AI_URL doit être une URL HTTP locale avec un port explicite.");
            }
            if (!isLoopback(uri.getHost())) {
                throw new IllegalArgumentException(
                        "Le démarrage automatique nécessite un DIAGNOSIS_AI_URL local.");
            }
            if (uri.getPort() > 65535) {
                throw new IllegalArgumentException("DIAGNOSIS_AI_URL : port invalide (1 à 65535).");
            }
            if (bindHost == null || !SAFE_BIND_HOST.matcher(bindHost).matches()) {
                throw new IllegalArgumentException(
                        "DIAGNOSIS_AI_BIND_HOST invalide : un nom d'hôte ou une adresse IP est attendu "
                                + "(sans espace ni caractère spécial, sans « - » initial).");
            }
            Path appFile = aiDirectory.resolve("app.py");
            if (!Files.isRegularFile(appFile)) {
                throw new IOException("Fichier FastAPI introuvable : " + appFile);
            }

            Path python = resolvePython();
            // Revu et durci : pas de shell (liste d'arguments), exécutable = fichier existant résolu depuis la configuration
            // serveur (jamais une entrée utilisateur), hôte validé par SAFE_BIND_HOST, port entier borné.
            // nosemgrep: java.lang.security.audit.command-injection-process-builder.command-injection-process-builder
            ProcessBuilder builder = new ProcessBuilder(
                    python.toString(),
                    "-m", "uvicorn",
                    "app:app",
                    "--host", bindHost,
                    "--port", Integer.toString(uri.getPort()),
                    "--log-level", "info");
            builder.directory(aiDirectory.toFile());
            builder.redirectErrorStream(true);
            if (!roboflowApiKey.isBlank()) {
                builder.environment().put("ROBOFLOW_API_KEY", roboflowApiKey);
            }
            builder.environment().putIfAbsent("OPENBLAS_NUM_THREADS", "1");
            builder.environment().putIfAbsent("OMP_NUM_THREADS", "1");
            builder.environment().putIfAbsent("MKL_NUM_THREADS", "1");

            process = builder.start();
            startupFailure = null;
            logger.info("Démarrage automatique du service IA dans {}.", aiDirectory);
            startOutputReader(process);
            process.onExit().thenAccept(exited -> {
                if (exited.exitValue() != 0) {
                    startupFailure = "Le service FastAPI s’est arrêté avec le code "
                            + exited.exitValue() + ". Vérifiez ROBOFLOW_API_KEY et les dépendances Python.";
                    logger.error(startupFailure);
                } else {
                    logger.info("Le processus du service IA s’est arrêté.");
                }
            });
        } catch (IOException | IllegalArgumentException | IllegalStateException ex) {
            startupFailure = ex.getMessage();
            logger.error("Impossible de démarrer automatiquement le service IA : {}", startupFailure);
        }
    }

    /** Dernier motif d'échec du démarrage automatique (null si aucun) ; visible pour les tests du paquet. */
    String startupFailure() {
        return startupFailure;
    }

    public void awaitReady() {
        if (isHealthy()) {
            return;
        }
        if (!autoStart) {
            throw unavailable("Le démarrage automatique du service IA est désactivé.");
        }
        startAfterBackendReady();

        long deadline = System.nanoTime() + startupTimeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (isHealthy()) {
                logger.info("Le service IA est prêt.");
                return;
            }
            Process current = process;
            if (current == null || !current.isAlive()) {
                throw unavailable(startupFailure == null
                        ? "Le processus FastAPI n’est pas actif."
                        : startupFailure);
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw unavailable("Attente du service IA interrompue.");
            }
        }
        throw unavailable("Le modèle IA n’a pas répondu dans le délai de démarrage de "
                + startupTimeout.toSeconds() + " secondes.");
    }

    @PreDestroy
    public void stopProcess() {
        Process current = process;
        if (current == null || !current.isAlive()) {
            return;
        }
        logger.info("Arrêt du processus IA démarré par le backend.");
        current.destroy();
        try {
            if (!current.waitFor(10, TimeUnit.SECONDS)) {
                current.destroyForcibly();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            current.destroyForcibly();
        }
    }

    private Path resolvePython() throws IOException {
        if (!configuredPython.isBlank()) {
            Path python = Path.of(configuredPython);
            if (!python.isAbsolute()) {
                python = aiDirectory.resolve(python).normalize();
            }
            if (!Files.isRegularFile(python)) {
                throw new IOException("Interpréteur Python introuvable : " + python);
            }
            return python;
        }

        boolean windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
        Path virtualEnvironmentPython = aiDirectory.resolve(windows
                ? "venv/Scripts/python.exe"
                : "venv/bin/python");
        if (!Files.isRegularFile(virtualEnvironmentPython)) {
            throw new IOException("Environnement Python introuvable : " + virtualEnvironmentPython);
        }
        return virtualEnvironmentPython;
    }

    private Path resolveAiDirectory(String configuredDirectory) {
        Path configuredPath = Path.of(configuredDirectory).toAbsolutePath().normalize();
        if (Files.isDirectory(configuredPath)) {
            return configuredPath;
        }
        Path workspaceRelativePath = Path.of("oliveconnect-ai").toAbsolutePath().normalize();
        if (Files.isDirectory(workspaceRelativePath)) {
            return workspaceRelativePath;
        }
        return configuredPath;
    }

    private boolean isHealthy() {
        HttpURLConnection connection = null;
        try {
            URI healthUri = URI.create(aiUrl.endsWith("/")
                    ? aiUrl + "health"
                    : aiUrl + "/health");
            connection = (HttpURLConnection) healthUri.toURL().openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(1000);
            connection.setReadTimeout(1000);
            return connection.getResponseCode() == HttpURLConnection.HTTP_OK;
        } catch (IOException | RuntimeException ex) {
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private boolean isLoopback(String host) {
        return host != null && (host.equalsIgnoreCase("localhost")
                || host.equals("127.0.0.1")
                || host.equals("::1")
                || host.equals("[::1]"));
    }

    private DiagnosisAiUnavailableException unavailable(String reason) {
        return new DiagnosisAiUnavailableException(
                "Le service d’analyse IA n’est pas prêt : " + reason, null);
    }

    private void startOutputReader(Process child) {
        Thread reader = new Thread(() -> {
            try (BufferedReader output = new BufferedReader(
                    new InputStreamReader(child.getInputStream()))) {
                String line;
                while ((line = output.readLine()) != null) {
                    logger.info("[diagnosis-ai] {}", line);
                }
            } catch (IOException ex) {
                if (child.isAlive()) {
                    logger.warn("Impossible de lire la sortie du service IA.", ex);
                }
            }
        }, "diagnosis-ai-output");
        reader.setDaemon(true);
        reader.start();
    }
}
