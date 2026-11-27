package oliveconnectBE.service.impl;

import oliveconnectBE.dao.EquipmentRepository;
import oliveconnectBE.dto.EquipmentRequest;
import oliveconnectBE.dto.EquipmentResponse;
import oliveconnectBE.dto.EquipmentRestockRequest;
import oliveconnectBE.entities.Equipment;
import oliveconnectBE.entities.enums.EquipmentType;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.mapper.EquipmentMapper;
import oliveconnectBE.service.interfaces.EquipmentService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class EquipmentServiceImpl implements EquipmentService {

    private final EquipmentRepository equipmentRepository;
    private final EquipmentMapper mapper;

    public EquipmentServiceImpl(EquipmentRepository equipmentRepository, EquipmentMapper mapper) {
        this.equipmentRepository = equipmentRepository;
        this.mapper = mapper;
    }

    @Override
    public EquipmentResponse create(EquipmentRequest request) {
        Equipment equipment = mapper.toEntity(request);
        equipment.setId(UUID.randomUUID());
        equipment.setCreatedAt(Instant.now());
        return mapper.toResponse(equipmentRepository.save(equipment));
    }

    @Override
    public List<EquipmentResponse> findAll(EquipmentType type, boolean lowStockOnly) {
        // Table de référence de taille modeste : filtres en mémoire, sans ALLOW FILTERING.
        return equipmentRepository.findAll().stream()
                .filter(e -> type == null || e.getType() == type)
                .filter(e -> !lowStockOnly || e.getQuantity() <= e.getLowStockThreshold())
                .sorted(Comparator.comparing(Equipment::getReference, String.CASE_INSENSITIVE_ORDER))
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public EquipmentResponse findById(UUID id) {
        return mapper.toResponse(getOrThrow(id));
    }

    @Override
    public EquipmentResponse update(UUID id, EquipmentRequest request) {
        Equipment equipment = getOrThrow(id);
        mapper.apply(request, equipment);
        return mapper.toResponse(equipmentRepository.save(equipment));
    }

    @Override
    public void delete(UUID id) {
        equipmentRepository.delete(getOrThrow(id));
    }

    @Override
    public EquipmentResponse restock(UUID id, EquipmentRestockRequest request) {
        Equipment equipment = getOrThrow(id);
        equipment.setQuantity(equipment.getQuantity() + request.quantity());
        equipment.setLastRestockedAt(Instant.now());
        return mapper.toResponse(equipmentRepository.save(equipment));
    }

    private Equipment getOrThrow(UUID id) {
        return equipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Équipement introuvable : " + id));
    }
}
