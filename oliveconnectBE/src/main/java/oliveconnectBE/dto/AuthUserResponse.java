package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.Role;

import java.util.UUID;

/** {@code language} : langue préférée de l'interface (fr / en), null si jamais choisie. */
public record AuthUserResponse(UUID id, String email, String fullName, Role role, String language) { }
