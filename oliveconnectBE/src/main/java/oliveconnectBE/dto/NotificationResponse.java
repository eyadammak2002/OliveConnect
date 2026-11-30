package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.NotificationPriority;

import java.time.Instant;
import java.util.UUID;

/**
 * Notification telle que la voit son destinataire ({@code userId}).
 * {@code direction} : FORWARD (vers l'acteur suivant) ou BACKWARD (retour vers un acteur précédent, avec
 * {@code reason} et {@code expectedAction}). {@code previousStatus} / {@code newStatus} : transition de l'objet métier.
 */
public record NotificationResponse(
        UUID id,
        UUID userId,
        String title,
        String message,
        String type,
        UUID referenceId,
        boolean isRead,
        Instant createdAt,
        String targetRoute,
        String entityType,
        UUID entityId,
        UUID senderId,
        String senderName,
        NotificationDirection direction,
        NotificationPriority priority,
        String action,
        String previousStatus,
        String newStatus,
        String reason,
        String expectedAction,
        Instant readAt) { }
