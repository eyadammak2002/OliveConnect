
package oliveconnectBE.dto;

import java.time.Instant;
import java.util.UUID;

public record TractorResponse(
        UUID id,
        String reference,
        String brand,
        String model,
        String registrationNumber,
        boolean available,
        Instant createdAt
) { }
