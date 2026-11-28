package oliveconnectBE.service.impl;

import oliveconnectBE.dto.EquipmentRequest;
import oliveconnectBE.dto.EquipmentResponse;
import oliveconnectBE.dto.EquipmentRestockRequest;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.EquipmentType;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.mapper.EquipmentMapper;
import oliveconnectBE.service.interfaces.EquipmentService;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class EquipmentServiceImpl implements EquipmentService {

    private static final String NOT_FOUND = "Équipement introuvable : ";

    private final ResourceStore resources;
    private final EquipmentMapper mapper;

    public EquipmentServiceImpl(ResourceStore resources, EquipmentMapper mapper) {
        this.resources = resources;
        this.mapper = mapper;
    }

    @Override
    public EquipmentResponse create(EquipmentRequest request) {
        return mapper.toResponse(resources.create(mapper.toEntity(request)));
    }

    @Override
    public List<EquipmentResponse> findAll(EquipmentType type, boolean lowStockOnly) {
        // Une seule partition (category = EQUIPMENT) ; filtres secondaires en mémoire.
        return resources.findAll(ResourceCategory.EQUIPMENT, null).stream()
                .filter(e -> type == null || mapper.type(e) == type)
                .filter(e -> !lowStockOnly || mapper.quantity(e) <= mapper.lowStockThreshold(e))
                .sorted(Comparator.comparing(Resource::getNameOrMatricule, String.CASE_INSENSITIVE_ORDER))
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public EquipmentResponse findById(UUID id) {
        return mapper.toResponse(getOrThrow(id));
    }

    @Override
    public EquipmentResponse update(UUID id, EquipmentRequest request) {
        Resource equipment = getOrThrow(id);
        mapper.apply(request, equipment);
        return mapper.toResponse(resources.save(equipment));
    }

    @Override
    public void delete(UUID id) {
        resources.delete(getOrThrow(id));
    }

    @Override
    public EquipmentResponse restock(UUID id, EquipmentRestockRequest request) {
        Resource equipment = getOrThrow(id);
        mapper.restock(equipment, request.quantity());
        return mapper.toResponse(resources.save(equipment));
    }

    private Resource getOrThrow(UUID id) {
        return resources.getOrThrow(ResourceCategory.EQUIPMENT, id, NOT_FOUND);
    }
}
