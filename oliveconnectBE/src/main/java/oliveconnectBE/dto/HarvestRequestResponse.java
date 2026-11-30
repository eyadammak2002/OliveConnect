package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.TourStatus;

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
        String urgencyReason,
        Instant createdAt,
        Instant updatedAt,
        UUID tourId,
        Instant scheduledDate,
        TourStatus tourStatus,
        String rejectionReason,
        UUID farmerId,
        String farmerName,
        Integer preferredHour,
        /* Vrai quand le pressoir a validé la réception de la tournée qui a collecté cette demande. */
        boolean receiptValidated) {
}
