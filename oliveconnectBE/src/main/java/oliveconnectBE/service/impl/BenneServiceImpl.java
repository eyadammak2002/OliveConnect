package oliveconnectBE.service.impl;

import oliveconnectBE.dto.BenneRequest;
import oliveconnectBE.dto.BenneResponse;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.mapper.BenneMapper;
import oliveconnectBE.service.interfaces.BenneService;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class BenneServiceImpl implements BenneService {

    private static final String NOT_FOUND = "Benne introuvable : ";

    private final ResourceStore resources;
    private final BenneMapper benneMapper;

    public BenneServiceImpl(ResourceStore resources, BenneMapper benneMapper) {
        this.resources = resources;
        this.benneMapper = benneMapper;
    }

    @Override
    public BenneResponse create(BenneRequest request) {
        return benneMapper.toResponse(resources.create(benneMapper.toEntity(request)));
    }

    @Override
    public List<BenneResponse> findAll(Boolean available) {
        return resources.findAll(ResourceCategory.BENNE, available).stream()
                .sorted(Comparator.comparing(Resource::getNameOrMatricule, String.CASE_INSENSITIVE_ORDER))
                .map(benneMapper::toResponse)
                .toList();
    }

    @Override
    public BenneResponse findById(UUID id) {
        return benneMapper.toResponse(getOrThrow(id));
    }

    @Override
    public BenneResponse update(UUID id, BenneRequest request) {
        Resource benne = getOrThrow(id);
        benneMapper.apply(benne, request);
        return benneMapper.toResponse(resources.save(benne));
    }

    @Override
    public void delete(UUID id) {
        resources.delete(getOrThrow(id));
    }

    @Override
    public long countAvailable() {
        return resources.countAvailable(ResourceCategory.BENNE);
    }

    private Resource getOrThrow(UUID id) {
        return resources.getOrThrow(ResourceCategory.BENNE, id, NOT_FOUND);
    }
}
