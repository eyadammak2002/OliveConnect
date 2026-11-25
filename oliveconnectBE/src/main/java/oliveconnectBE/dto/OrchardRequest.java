package oliveconnectBE.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OrchardRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(max = 100) String governorate,
        @NotBlank @Size(max = 100) String delegation,
        @NotBlank @Size(max = 250) String address,
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") @Digits(integer = 2, fraction = 7) Double latitude,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") @Digits(integer = 3, fraction = 7) Double longitude,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal area,
        @NotEmpty List<@NotNull UUID> oliveVarieties,
        @NotNull @Min(1) @Max(10000000) Integer oliveTreeCount,
        @NotNull OrchardStatus orchardStatus,
        @NotNull MaturityStatus maturityStatus) {
}
