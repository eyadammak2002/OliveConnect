package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.ReceiptQuality;

import java.time.Instant;
import java.util.UUID;

public record ReceiptResponse(UUID id, UUID millId, UUID tourId, String benneReference,
                              double weightKg, ReceiptQuality quality, Double acidityPercent,
                              String notes, UUID receivedBy, Instant receivedAt,
                              oliveconnectBE.entities.enums.ReceiptStatus status, String statusReason,
                              Instant updatedAt) { }
