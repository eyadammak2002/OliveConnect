package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.TourCompletionRequest;
import oliveconnectBE.dto.TourCreateRequest;
import oliveconnectBE.dto.TourResponse;
import oliveconnectBE.dto.TourUpdateRequest;
import oliveconnectBE.dto.TeamLeaderResponse;

import java.util.List;
import java.util.UUID;

public interface TourService {
    TourResponse create(UUID managerId, TourCreateRequest request);
    TourResponse update(UUID tourId, TourUpdateRequest request);
    void cancel(UUID tourId);
    List<TourResponse> findAll();
    List<TourResponse> findMine(UUID teamLeaderId);
    TourResponse start(UUID teamLeaderId, UUID tourId);
    TourResponse complete(UUID teamLeaderId, UUID tourId, TourCompletionRequest request);
    List<TeamLeaderResponse> findTeamLeaders();
}