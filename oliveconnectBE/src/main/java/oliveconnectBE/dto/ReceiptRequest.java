package oliveconnectBE.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import oliveconnectBE.entities.enums.ReceiptQuality;

import java.util.UUID;

public record ReceiptRequest(
        @NotNull UUID millId,
        UUID tourId,
        @NotBlank @Size(max = 60) String benneReference,
        @NotNull @DecimalMin(value = "0.0", inclusive = false) Double weightKg,
        @NotNull ReceiptQuality quality,
        @DecimalMin("0.0") @DecimalMax("100.0") Double acidityPercent,
        @Size(max = 500) String notes) { }
