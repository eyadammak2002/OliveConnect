package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.EquipmentType;

import java.time.Instant;
import java.util.UUID;

public record EquipmentResponse(UUID id, EquipmentType type, String reference, int quantity,
                                int lowStockThreshold, boolean lowStock,
                                Instant lastRestockedAt, Instant createdAt) { }
