package oliveconnectBE.dto;

import java.time.Instant;
import java.util.UUID;

public record WorkerResponse(UUID id, String fullName, String phone, String skill,
                             boolean available, Instant createdAt) { }
