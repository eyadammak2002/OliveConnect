package oliveconnectBE.events;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Périmètre d'une action utilisateur (une requête HTTP) : les événements métier et les notifications
 * y sont accumulés puis émis une seule fois, après la réussite de l'action. Une action en échec n'émet rien.
 * Hors périmètre (tâche planifiée, démarrage), les émissions sont immédiates.
 */
@Component
public class ActionScope {

    private static final class Batch {
        private int depth;
        private final List<BusinessEvent> events = new ArrayList<>();
        private final List<PendingNotification> notifications = new ArrayList<>();
    }

    private final ThreadLocal<Batch> current = new ThreadLocal<>();
    private final ThreadLocal<Boolean> system = new ThreadLocal<>();

    public void begin() {
        Batch batch = current.get();
        if (batch == null) {
            batch = new Batch();
            current.set(batch);
        }
        batch.depth++;
    }

    public boolean isActive() {
        return current.get() != null;
    }

    /** true quand l'appel termine le périmètre le plus externe (c'est alors le moment d'émettre). */
    public boolean isOutermost() {
        Batch batch = current.get();
        return batch != null && batch.depth == 1;
    }

    public void addEvent(BusinessEvent event) {
        current.get().events.add(event);
    }

    public void addNotification(PendingNotification notification) {
        current.get().notifications.add(notification);
    }

    /** Retire les événements accumulés (le périmètre reste ouvert pour capter les notifications qu'ils produisent). */
    public List<BusinessEvent> drainEvents() {
        Batch batch = current.get();
        if (batch == null) return List.of();
        List<BusinessEvent> events = new ArrayList<>(batch.events);
        batch.events.clear();
        return events;
    }

    /** Ferme un niveau ; au niveau le plus externe, rend les notifications en attente et libère le périmètre. */
    public List<PendingNotification> end() {
        Batch batch = current.get();
        if (batch == null) return List.of();
        if (--batch.depth > 0) return List.of();
        current.remove();
        return batch.notifications;
    }

    /** Exécute une tâche système (sans utilisateur connecté) dont les changements doivent être historisés. */
    public void runAsSystem(Runnable task) {
        system.set(Boolean.TRUE);
        try {
            task.run();
        } finally {
            system.remove();
        }
    }

    public boolean isSystem() {
        return Boolean.TRUE.equals(system.get());
    }
}
