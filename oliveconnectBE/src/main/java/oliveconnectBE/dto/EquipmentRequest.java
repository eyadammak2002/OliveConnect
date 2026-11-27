package oliveconnectBE.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import oliveconnectBE.entities.enums.EquipmentType;

public record EquipmentRequest(
        @NotNull EquipmentType type,
        @NotBlank @Size(max = 60) String reference,
        @NotNull @Min(0) Integer quantity,
        @NotNull @Min(0) Integer lowStockThreshold) { }
