package oliveconnectBE.dto;

import java.time.Instant;
import java.util.UUID;

public record MillResponse(UUID id, String name, String location, double dailyCapacityKg,
                           double availableCapacityKg, Instant capacityUpdatedAt,
                           boolean active, Instant createdAt) { }
