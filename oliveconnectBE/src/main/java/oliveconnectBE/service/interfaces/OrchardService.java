package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.OrchardRequest;
import oliveconnectBE.dto.OrchardResponse;
import oliveconnectBE.dto.PublicOrchardResponse;

import java.util.List;
import java.util.UUID;

public interface OrchardService {
    List<OrchardResponse> findMine(UUID farmerId);
    List<PublicOrchardResponse> findPublic();
    long countByFarmer(UUID farmerId);
    OrchardResponse findMine(UUID farmerId, UUID orchardId);
    OrchardResponse create(UUID farmerId, OrchardRequest request);
    OrchardResponse update(UUID farmerId, UUID orchardId, OrchardRequest request);
    void delete(UUID farmerId, UUID orchardId);
}
