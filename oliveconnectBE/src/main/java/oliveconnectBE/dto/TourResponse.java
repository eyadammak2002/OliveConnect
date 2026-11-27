package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.TourStatus;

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
        UUID tractorId,
        List<UUID> benneIds,
        List<UUID> workerIds,
        String resourcesSummary,
        Integer harvestedQuantityKg,
        String notes,
        Instant createdAt,
        Instant updatedAt) { }