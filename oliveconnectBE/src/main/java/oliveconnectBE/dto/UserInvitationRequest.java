package oliveconnectBE.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import oliveconnectBE.entities.enums.Role;

public record UserInvitationRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(max = 150) String fullName,
        @NotNull Role role) { }
