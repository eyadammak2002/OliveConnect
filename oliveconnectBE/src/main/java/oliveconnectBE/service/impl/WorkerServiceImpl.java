package oliveconnectBE.service.impl;

import oliveconnectBE.dao.WorkerRepository;
import oliveconnectBE.dto.WorkerRequest;
import oliveconnectBE.dto.WorkerResponse;
import oliveconnectBE.entities.Worker;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.mapper.WorkerMapper;
import oliveconnectBE.service.interfaces.WorkerService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class WorkerServiceImpl implements WorkerService {

    private final WorkerRepository workerRepository;
    private final WorkerMapper mapper;

    public WorkerServiceImpl(WorkerRepository workerRepository, WorkerMapper mapper) {
        this.workerRepository = workerRepository;
        this.mapper = mapper;
    }

    @Override
    public WorkerResponse create(WorkerRequest request) {
        Worker worker = mapper.toEntity(request);
        worker.setId(UUID.randomUUID());
        worker.setCreatedAt(Instant.now());
        if (request.available() == null) {
            worker.setAvailable(true);
        }
        return mapper.toResponse(workerRepository.save(worker));
    }

    @Override
    public List<WorkerResponse> findAll(Boolean available) {
        // Table de référence de taille modeste : filtre en mémoire, sans ALLOW FILTERING.
        return workerRepository.findAll().stream()
                .filter(w -> available == null || w.isAvailable() == available)
                .sorted(Comparator.comparing(Worker::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public WorkerResponse findById(UUID id) {
        return mapper.toResponse(getOrThrow(id));
    }

    @Override
    public WorkerResponse update(UUID id, WorkerRequest request) {
        Worker worker = getOrThrow(id);
        mapper.apply(request, worker);
        return mapper.toResponse(workerRepository.save(worker));
    }

    @Override
    public void delete(UUID id) {
        workerRepository.delete(getOrThrow(id));
    }

    @Override
    public long countAvailable() {
        return workerRepository.findAll().stream().filter(Worker::isAvailable).count();
    }

    private Worker getOrThrow(UUID id) {
        return workerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ouvrier introuvable : " + id));
    }
}
