package oliveconnectBE.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Tournée à modifier. L'ordre de {@code harvestRequestIds} est l'ordre des étapes (stopOrder 1, 2, 3…).
 * {@code rainWarningAcknowledged} est obligatoire lorsque la probabilité de pluie du jour dépasse le seuil.
 */
public record TourUpdateRequest(
        @NotEmpty List<UUID> harvestRequestIds,
        @NotNull Instant scheduledDate,
        @NotNull UUID teamLeaderId,
        @NotNull UUID pressoirId,
        List<UUID> tractorIds,
        List<UUID> benneIds,
        List<UUID> workerIds,
        List<UUID> equipmentIds,
        boolean rainWarningAcknowledged,
        @Size(max = 1000) String resourcesSummary,
        @Size(max = 2000) String notes) { }
