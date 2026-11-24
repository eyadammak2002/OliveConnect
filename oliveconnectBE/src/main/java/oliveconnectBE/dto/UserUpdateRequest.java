package oliveconnectBE.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import oliveconnectBE.entities.enums.Role;

public record UserUpdateRequest(@NotBlank String fullName, @NotNull Role role) { }