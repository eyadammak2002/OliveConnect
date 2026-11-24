package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.Role;

import java.util.UUID;

public record AuthUserResponse(UUID id, String email, String fullName, Role role) { }
