package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.MillCapacityRequest;
import oliveconnectBE.dto.MillDaySummary;
import oliveconnectBE.dto.MillRequest;
import oliveconnectBE.dto.MillResponse;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface MillService {
    MillResponse create(MillRequest request);
    List<MillResponse> findAll();
    MillResponse findById(UUID id);
    MillResponse update(UUID id, MillRequest request);
    void delete(UUID id);
    MillResponse updateCapacity(UUID id, MillCapacityRequest request);
    MillDaySummary summary(UUID id, LocalDate date);
}
