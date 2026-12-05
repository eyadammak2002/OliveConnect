package oliveconnectBE.dto;

import java.time.Instant;
import java.util.UUID;

/** {@code language} : langue préférée de l'interface (fr / en), null si jamais choisie. */
public record UserResponse(UUID id, String email, String fullName, String role, Instant createdAt, boolean enabled,
                           String language) { }