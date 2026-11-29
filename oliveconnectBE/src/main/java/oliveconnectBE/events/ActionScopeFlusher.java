package oliveconnectBE.events;

import oliveconnectBE.service.impl.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/** Termine un périmètre d'action : émet événements puis notifications si l'action a réussi, sinon les abandonne. */
@Component
public class ActionScopeFlusher {

    private static final Logger log = LoggerFactory.getLogger(ActionScopeFlusher.class);

    private final ActionScope scope;
    private final BusinessEventDispatcher dispatcher;
    private final NotificationService notifications;

    public ActionScopeFlusher(ActionScope scope, BusinessEventDispatcher dispatcher, NotificationService notifications) {
        this.scope = scope;
        this.dispatcher = dispatcher;
        this.notifications = notifications;
    }

    public void complete(boolean success) {
        if (!scope.isActive()) return;
        boolean outermost = scope.isOutermost();
        try {
            if (success && outermost) {
                // Le périmètre reste ouvert : les notifications produites par les événements rejoignent la file.
                dispatcher.dispatch(scope.drainEvents());
            }
        } catch (RuntimeException ex) {
            log.error("Émission des événements métier impossible.", ex);
        } finally {
            List<PendingNotification> pending = scope.end();
            if (success && outermost) notifications.deliver(pending);
        }
    }
}
