package oliveconnectBE.mapper;

import oliveconnectBE.dto.EquipmentRequest;
import oliveconnectBE.dto.EquipmentResponse;
import oliveconnectBE.entities.Equipment;
import org.springframework.stereotype.Component;

@Component
public class EquipmentMapper {

    public Equipment toEntity(EquipmentRequest request) {
        Equipment equipment = new Equipment();
        apply(request, equipment);
        return equipment;
    }

    /** Copie les champs de la requête (id, createdAt et lastRestockedAt ne changent pas). */
    public void apply(EquipmentRequest request, Equipment equipment) {
        equipment.setType(request.type());
        equipment.setReference(request.reference().trim());
        equipment.setQuantity(request.quantity());
        equipment.setLowStockThreshold(request.lowStockThreshold());
    }

    public EquipmentResponse toResponse(Equipment e) {
        return new EquipmentResponse(e.getId(), e.getType(), e.getReference(), e.getQuantity(),
                e.getLowStockThreshold(), e.getQuantity() <= e.getLowStockThreshold(),
                e.getLastRestockedAt(), e.getCreatedAt());
    }
}
