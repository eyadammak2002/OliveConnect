package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.MaturityStatus;

import java.math.BigDecimal;

public record PublicOrchardResponse(
        String name,
        String governorate,
        String delegation,
        BigDecimal area,
        String oliveVarieties,
        Integer oliveTreeCount,
        MaturityStatus maturityStatus) {
}
