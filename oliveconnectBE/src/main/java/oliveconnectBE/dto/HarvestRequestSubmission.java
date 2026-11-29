package oliveconnectBE.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import oliveconnectBE.entities.enums.HarvestRequestType;

import java.time.LocalDate;
import java.util.UUID;

public record HarvestRequestSubmission(
        @NotNull UUID orchardId,
        @NotNull HarvestRequestType requestType,
        LocalDate preferredDate,
        /** Heure de début du créneau (8 à 16), obligatoire pour une récolte planifiée. */
        @Min(8) @Max(16) Integer preferredHour,
        @NotNull @Min(1) @Max(1000000) Integer estimatedQuantityKg,
        @Size(max = 1000) String notes,
        @Size(max = 1000) String urgencyReason) {
}
