package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.EquipmentRequest;
import oliveconnectBE.dto.EquipmentResponse;
import oliveconnectBE.dto.EquipmentRestockRequest;
import oliveconnectBE.entities.enums.EquipmentType;

import java.util.List;
import java.util.UUID;

public interface EquipmentService {
    EquipmentResponse create(EquipmentRequest request);
    List<EquipmentResponse> findAll(EquipmentType type, boolean lowStockOnly);
    EquipmentResponse findById(UUID id);
    EquipmentResponse update(UUID id, EquipmentRequest request);
    void delete(UUID id);
    EquipmentResponse restock(UUID id, EquipmentRestockRequest request);
}
