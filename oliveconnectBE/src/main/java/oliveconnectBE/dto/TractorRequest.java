
package oliveconnectBE.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TractorRequest(
        @NotBlank @Size(max = 50) String reference,
        @NotBlank @Size(max = 80) String brand,
        @NotBlank @Size(max = 80) String model,
        @Size(max = 30) String registrationNumber,
        Boolean available
) { }
