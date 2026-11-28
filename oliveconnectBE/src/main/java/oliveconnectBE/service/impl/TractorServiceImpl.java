package oliveconnectBE.service.impl;

import oliveconnectBE.dto.TractorRequest;
import oliveconnectBE.dto.TractorResponse;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.mapper.TractorMapper;
import oliveconnectBE.service.interfaces.TractorService;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class TractorServiceImpl implements TractorService {

    private static final String NOT_FOUND = "Tracteur introuvable : ";

    private final ResourceStore resources;
    private final TractorMapper mapper;

    public TractorServiceImpl(ResourceStore resources, TractorMapper mapper) {
        this.resources = resources;
        this.mapper = mapper;
    }

    @Override
    public TractorResponse create(TractorRequest request) {
        return mapper.toResponse(resources.create(mapper.toEntity(request)));
    }

    @Override
    public List<TractorResponse> findAll(Boolean available) {
        return resources.findAll(ResourceCategory.TRACTOR, available).stream()
                .sorted(Comparator.comparing(Resource::getNameOrMatricule, String.CASE_INSENSITIVE_ORDER))
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public TractorResponse findById(UUID id) {
        return mapper.toResponse(getOrThrow(id));
    }

    @Override
    public TractorResponse update(UUID id, TractorRequest request) {
        Resource tractor = getOrThrow(id);
        mapper.apply(request, tractor);
        return mapper.toResponse(resources.save(tractor));
    }

    @Override
    public void delete(UUID id) {
        resources.delete(getOrThrow(id));
    }

    @Override
    public long countAvailable() {
        return resources.countAvailable(ResourceCategory.TRACTOR);
    }

    private Resource getOrThrow(UUID id) {
        return resources.getOrThrow(ResourceCategory.TRACTOR, id, NOT_FOUND);
    }
}
