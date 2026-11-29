package oliveconnectBE.dto;

import java.time.Instant;
import java.util.UUID;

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
        UUID entityId) { }