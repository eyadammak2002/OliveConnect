package oliveconnectBE.events;

import oliveconnectBE.entities.enums.Role;

import java.util.Set;
import java.util.UUID;

/**
 * Notification en attente de la fin de l'action (destinataire = un utilisateur ou un ensemble de rôles).
 * entityType / entityId désignent l'objet métier concerné (null pour les notifications sans objet suivi) ;
 * {@code details} porte l'expéditeur, la transition de statut, le motif et les surcharges du catalogue.
 */
public record PendingNotification(UUID userId, Set<Role> roles, String title, String message, String type,
                                  UUID referenceId, String entityType, UUID entityId, NotificationDetails details) {

    public PendingNotification {
        if (details == null) details = NotificationDetails.NONE;
    }

    public PendingNotification(UUID userId, Set<Role> roles, String title, String message, String type,
                               UUID referenceId, String entityType, UUID entityId) {
        this(userId, roles, title, message, type, referenceId, entityType, entityId, NotificationDetails.NONE);
    }

    public PendingNotification withDetails(NotificationDetails value) {
        return new PendingNotification(userId, roles, title, message, type, referenceId, entityType, entityId, value);
    }
}
