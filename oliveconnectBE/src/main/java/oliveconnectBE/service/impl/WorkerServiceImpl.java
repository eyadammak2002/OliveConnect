package oliveconnectBE.service.impl;

import oliveconnectBE.dto.WorkerRequest;
import oliveconnectBE.dto.WorkerResponse;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.mapper.WorkerMapper;
import oliveconnectBE.service.interfaces.WorkerService;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class WorkerServiceImpl implements WorkerService {

    private static final String NOT_FOUND = "Ouvrier introuvable : ";

    private final ResourceStore resources;
    private final WorkerMapper mapper;

    public WorkerServiceImpl(ResourceStore resources, WorkerMapper mapper) {
        this.resources = resources;
        this.mapper = mapper;
    }

    @Override
    public WorkerResponse create(WorkerRequest request) {
        return mapper.toResponse(resources.create(mapper.toEntity(request)));
    }

    @Override
    public List<WorkerResponse> findAll(Boolean available) {
        return resources.findAll(ResourceCategory.WORKER, available).stream()
                .sorted(Comparator.comparing(Resource::getNameOrMatricule, String.CASE_INSENSITIVE_ORDER))
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public WorkerResponse findById(UUID id) {
        return mapper.toResponse(getOrThrow(id));
    }

    @Override
    public WorkerResponse update(UUID id, WorkerRequest request) {
        Resource worker = getOrThrow(id);
        mapper.apply(request, worker);
        return mapper.toResponse(resources.save(worker));
    }

    @Override
    public void delete(UUID id) {
        resources.delete(getOrThrow(id));
    }

    @Override
    public long countAvailable() {
        return resources.countAvailable(ResourceCategory.WORKER);
    }

    private Resource getOrThrow(UUID id) {
        return resources.getOrThrow(ResourceCategory.WORKER, id, NOT_FOUND);
    }
}
