package oliveconnectBE.dto;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String email, String fullName, String role, Instant createdAt, boolean enabled) { }