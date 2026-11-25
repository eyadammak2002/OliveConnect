package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OrchardMapDTO(
        UUID id,
        UUID farmerId,
        String orchardName,
        String farmerName,
        BigDecimal area,
        String oliveVarieties,
        MaturityStatus maturityStatus,
        OrchardStatus orchardStatus,
        HarvestRequestStatus harvestStatus,
        Double latitude,
        Double longitude,
        boolean urgentAlert,
        List<String> alerts) {
}
