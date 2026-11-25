package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record OrchardSummaryResponse(
        UUID id,
        String name,
        String governorate,
        String delegation,
        BigDecimal area,
        Integer oliveTreeCount,
        OrchardStatus orchardStatus,
        MaturityStatus maturityStatus) {
}
