package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.OliveVarietyRequest;
import oliveconnectBE.dto.OliveVarietyResponse;

import java.util.List;
import java.util.UUID;

public interface OliveVarietyService {
    List<OliveVarietyResponse> findActive();
    List<OliveVarietyResponse> findAll();
    List<String> resolveActiveLabels(List<UUID> ids);
    boolean isActiveLabel(String label);
    boolean isKnownLabel(String label);
    OliveVarietyResponse create(OliveVarietyRequest request);
    OliveVarietyResponse update(UUID id, OliveVarietyRequest request);
}
