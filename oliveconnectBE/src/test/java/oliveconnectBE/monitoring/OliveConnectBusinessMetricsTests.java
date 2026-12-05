package oliveconnectBE.monitoring;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.user.SimpUserRegistry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OliveConnectBusinessMetricsTests {

    @Test
    void recordsBusinessOutcomesWithoutUserIdentityTags() {
        var registry = new SimpleMeterRegistry();
        SimpUserRegistry users = mock(SimpUserRegistry.class);
        when(users.getUserCount()).thenReturn(3);
        var metrics = new OliveConnectBusinessMetrics(registry, users);

        metrics.registrationSubmitted();
        metrics.loginSucceeded();
        metrics.loginFailed();
        metrics.notificationPersisted();
        metrics.notificationPublished();
        metrics.notificationPublishFailed();

        assertEquals(1.0, registry.get("oliveconnect.registration.submissions").counter().count());
        assertEquals(1.0, registry.get("oliveconnect.auth.logins").tag("outcome", "success").counter().count());
        assertEquals(1.0, registry.get("oliveconnect.auth.logins").tag("outcome", "failure").counter().count());
        assertEquals(1.0, registry.get("oliveconnect.notifications").tag("outcome", "persisted").counter().count());
        assertEquals(1.0, registry.get("oliveconnect.notifications")
                .tag("outcome", "websocket_published").counter().count());
        assertEquals(1.0, registry.get("oliveconnect.notifications")
                .tag("outcome", "websocket_failed").counter().count());
        assertEquals(3.0, registry.get("oliveconnect.websocket.active.users").gauge().value());
    }
}
