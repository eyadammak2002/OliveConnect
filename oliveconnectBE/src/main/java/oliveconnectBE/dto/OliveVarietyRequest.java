package oliveconnectBE.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OliveVarietyRequest(
        @NotBlank @Size(max = 100) String label,
        @NotNull Boolean active) {
}
