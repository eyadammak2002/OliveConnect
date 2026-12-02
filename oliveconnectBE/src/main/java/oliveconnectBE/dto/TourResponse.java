package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TourResponse(
        UUID id,
        Instant scheduledDate,
        TourStatus status,
        UUID teamLeaderId,
        String teamLeaderName,
        UUID createdByManagerId,
        List<UUID> harvestRequestIds,
        List<HarvestRequestResponse> harvestRequests,
        /** Premier tracteur (compatibilité) ; voir {@code tractorIds}. */
        UUID tractorId,
        List<UUID> tractorIds,
        List<UUID> benneIds,
        List<UUID> workerIds,
        List<UUID> equipmentIds,
        UUID pressoirId,
        String pressoirName,
        List<TourStop> stops,
        List<ResourceSnapshot> assignedResources,
        String resourcesSummary,
        /* Total déclaré à la clôture par le chef d'équipe (somme de ses saisies par verger). */
        Integer harvestedQuantityKg,
        /* Quantité récoltée selon la règle commune (HarvestQuantities) : à afficher partout ; null si non saisie. */
        Double harvestedKg,
        String notes,
        Instant createdAt,
        Instant updatedAt) { }
