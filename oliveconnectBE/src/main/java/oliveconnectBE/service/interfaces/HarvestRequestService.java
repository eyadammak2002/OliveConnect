package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.HarvestSlotDtos.DayAvailability;
import oliveconnectBE.dto.HarvestSlotDtos.DaySlot;
import oliveconnectBE.dto.HarvestRequestSubmission;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

public interface HarvestRequestService {
    List<HarvestRequestResponse> findMine(UUID farmerId);
    List<HarvestRequestResponse> findQueue(HarvestRequestStatus status, HarvestRequestType type);
    List<HarvestRequestResponse> findApproved();
    HarvestRequestResponse approve(UUID requestId);
    HarvestRequestResponse reject(UUID requestId, String reason);
    HarvestRequest getByRequestId(UUID requestId);
    HarvestRequest saveAndIndex(HarvestRequest entity);
    HarvestRequestResponse response(HarvestRequest entity);
    HarvestRequestResponse create(UUID farmerId, HarvestRequestSubmission request);
    HarvestRequestResponse update(UUID farmerId, UUID requestId, HarvestRequestSubmission request);
    HarvestRequestResponse cancel(UUID farmerId, UUID requestId);
    List<DayAvailability> availability(YearMonth month);
    List<DaySlot> daySchedule(LocalDate date, UUID viewerId, boolean seeAll);

    /** Propage un changement de nom de l'agriculteur dans la référence étendue de ses demandes. */
    void refreshFarmerName(UUID farmerId, String farmerName);
}
