package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.OrchardMapDTO;
import oliveconnectBE.dto.OrchardMapStatisticsDTO;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.MaturityStatus;

import java.util.List;
import java.util.UUID;

public interface OrchardMapService {
    List<OrchardMapDTO> findMap(UUID userId, String role);
    OrchardMapDTO findById(UUID userId, String role, UUID orchardId);
    OrchardMapStatisticsDTO statistics(UUID userId, String role);
    List<OrchardMapDTO> search(
            UUID userId,
            String role,
            String query,
            UUID farmerId,
            String variety,
            MaturityStatus maturityStatus,
            HarvestRequestStatus harvestStatus,
            Boolean urgentAlert);
}
