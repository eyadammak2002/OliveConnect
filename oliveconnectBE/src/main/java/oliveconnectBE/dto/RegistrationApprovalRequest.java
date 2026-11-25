package oliveconnectBE.dto;

import jakarta.validation.constraints.NotNull;
import oliveconnectBE.entities.enums.Role;

public record RegistrationApprovalRequest(@NotNull Role role) {
}
