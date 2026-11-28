package oliveconnectBE.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** Capacité de traitement disponible communiquée par le responsable du pressoir (kg). */
public record MillCapacityRequest(@NotNull @PositiveOrZero Double availableCapacityKg) { }
