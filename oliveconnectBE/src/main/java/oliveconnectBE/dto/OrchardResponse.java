package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrchardResponse(
        UUID id,
        UUID farmerId,
        String name,
        String governorate,
        String delegation,
        String address,
        Double latitude,
        Double longitude,
        BigDecimal area,
        String oliveVarieties,
        Integer oliveTreeCount,
        OrchardStatus orchardStatus,
        MaturityStatus maturityStatus,
        Instant createdAt,
        Instant updatedAt) {
}
