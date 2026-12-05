package oliveconnectBE.events;

import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.NotificationPriority;

import java.util.UUID;

/**
 * Contexte d'une notification : qui a agi, transition de statut de l'objet métier, motif d'un retour,
 * et éventuelles surcharges du catalogue (sens, priorité, action attendue). Tous les champs sont facultatifs :
 * ce qui manque est complété par {@link NotificationCatalog} et par l'utilisateur connecté.
 */
public record NotificationDetails(UUID senderId, String senderName, String previousStatus, String newStatus,
                                  String reason, NotificationDirection direction, NotificationPriority priority,
                                  String expectedAction) {

    public static final NotificationDetails NONE = new NotificationDetails(null, null, null, null, null, null, null, null);

    public static NotificationDetails transition(Object previousStatus, Object newStatus) {
        return NONE.withTransition(previousStatus, newStatus);
    }

    public NotificationDetails withTransition(Object previous, Object next) {
        return new NotificationDetails(senderId, senderName, text(previous), text(next), reason, direction, priority,
                expectedAction);
    }

    public NotificationDetails withReason(String value) {
        return new NotificationDetails(senderId, senderName, previousStatus, newStatus, blankToNull(value), direction,
                priority, expectedAction);
    }

    public NotificationDetails withSender(UUID id, String name) {
        return new NotificationDetails(id, name, previousStatus, newStatus, reason, direction, priority, expectedAction);
    }

    public NotificationDetails withPriority(NotificationPriority value) {
        return new NotificationDetails(senderId, senderName, previousStatus, newStatus, reason, direction, value,
                expectedAction);
    }

    public NotificationDetails withDirection(NotificationDirection value) {
        return new NotificationDetails(senderId, senderName, previousStatus, newStatus, reason, value, priority,
                expectedAction);
    }

    /** Complète les champs vides avec ceux d'une autre notification de la même action (doublon fusionné). */
    public NotificationDetails mergedWith(NotificationDetails other) {
        if (other == null) return this;
        return new NotificationDetails(
                senderId != null ? senderId : other.senderId,
                senderName != null ? senderName : other.senderName,
                previousStatus != null ? previousStatus : other.previousStatus,
                newStatus != null ? newStatus : other.newStatus,
                reason != null ? reason : other.reason,
                direction != null ? direction : other.direction,
                priority != null ? priority : other.priority,
                expectedAction != null ? expectedAction : other.expectedAction);
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
