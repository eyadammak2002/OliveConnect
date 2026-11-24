package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.WorkerRequest;
import oliveconnectBE.dto.WorkerResponse;

import java.util.List;
import java.util.UUID;

public interface WorkerService {
    WorkerResponse create(WorkerRequest request);
    List<WorkerResponse> findAll(Boolean available);
    WorkerResponse findById(UUID id);
    WorkerResponse update(UUID id, WorkerRequest request);
    void delete(UUID id);
    long countAvailable();
}
