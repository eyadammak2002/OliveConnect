package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.HarvestRequestSubmission;

import java.util.List;
import java.util.UUID;

public interface HarvestRequestService {
    List<HarvestRequestResponse> findMine(UUID farmerId);
    HarvestRequestResponse create(UUID farmerId, HarvestRequestSubmission request);
    HarvestRequestResponse update(UUID farmerId, UUID requestId, HarvestRequestSubmission request);
    HarvestRequestResponse cancel(UUID farmerId, UUID requestId);
}
