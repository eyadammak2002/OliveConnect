package oliveconnectBE.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Quantité reçue lors d'un approvisionnement (toujours positive). */
public record EquipmentRestockRequest(@NotNull @Min(1) @Max(100000) Integer quantity) { }
