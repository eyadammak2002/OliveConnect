package oliveconnectBE.dto;

import java.time.Instant;
import java.util.UUID;

public record BenneResponse(
    UUID id,
    String reference,
    String type,
    Double capacity,
    String registrationNumber,
    boolean available,
    Instant createdAt
) {}