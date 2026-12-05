package oliveconnectBE.monitoring;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Component;

@Component
public class OliveConnectBusinessMetrics {

    private final Counter registrationsSubmitted;
    private final Counter successfulLogins;
    private final Counter failedLogins;
    private final Counter notificationsPersisted;
    private final Counter notificationPersistenceFailures;
    private final Counter notificationsPublished;
    private final Counter notificationPublishFailures;

    public OliveConnectBusinessMetrics(MeterRegistry registry, SimpUserRegistry simpUserRegistry) {
        this.registrationsSubmitted = Counter.builder("oliveconnect.registration.submissions")
            .description("Registration requests successfully persisted")
            .register(registry);
        this.successfulLogins = loginCounter(registry, "success");
        this.failedLogins = loginCounter(registry, "failure");
        this.notificationsPersisted = notificationCounter(registry, "persisted");
        this.notificationPersistenceFailures = notificationCounter(registry, "persistence_failed");
        this.notificationsPublished = notificationCounter(registry, "websocket_published");
        this.notificationPublishFailures = notificationCounter(registry, "websocket_failed");
        Gauge.builder("oliveconnect.websocket.active.users", simpUserRegistry, SimpUserRegistry::getUserCount)
            .description("Currently connected unique STOMP users; no user identifiers are exported")
            .register(registry);
    }

    public void registrationSubmitted() {
        registrationsSubmitted.increment();
    }

    public void loginSucceeded() {
        successfulLogins.increment();
    }

    public void loginFailed() {
        failedLogins.increment();
    }

    public void notificationPersisted() {
        notificationsPersisted.increment();
    }

    public void notificationPersistenceFailed() {
        notificationPersistenceFailures.increment();
    }

    public void notificationPublished() {
        notificationsPublished.increment();
    }

    public void notificationPublishFailed() {
        notificationPublishFailures.increment();
    }

    private static Counter loginCounter(MeterRegistry registry, String outcome) {
        return Counter.builder("oliveconnect.auth.logins")
            .tag("outcome", outcome)
            .description("Authentication attempts by outcome")
            .register(registry);
    }

    private static Counter notificationCounter(MeterRegistry registry, String outcome) {
        return Counter.builder("oliveconnect.notifications")
            .tag("outcome", outcome)
            .description("Notification persistence and WebSocket delivery outcomes")
            .register(registry);
    }
}
