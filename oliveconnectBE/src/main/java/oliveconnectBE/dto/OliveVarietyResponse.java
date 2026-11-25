package oliveconnectBE.dto;

import java.time.Instant;
import java.util.UUID;

public record OliveVarietyResponse(
        UUID code,
        String label,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {
}
