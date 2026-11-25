package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record HarvestRequestResponse(
        UUID id,
        UUID orchardId,
        String orchardName,
        HarvestRequestType requestType,
        HarvestRequestStatus status,
        LocalDate preferredDate,
        Integer estimatedQuantityKg,
        String notes,
        Instant createdAt,
        Instant updatedAt) {
}
