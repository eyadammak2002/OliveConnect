package oliveconnectBE.mapper;

import oliveconnectBE.dto.EquipmentRequest;
import oliveconnectBE.dto.EquipmentResponse;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.EquipmentType;
import oliveconnectBE.entities.enums.ResourceCategory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.EQUIPMENT_TYPE;
import static oliveconnectBE.entities.ResourceAttributes.LAST_RESTOCKED_AT;
import static oliveconnectBE.entities.ResourceAttributes.LOW_STOCK_THRESHOLD;
import static oliveconnectBE.entities.ResourceAttributes.QUANTITY;

@Component
public class EquipmentMapper {

    public Resource toEntity(EquipmentRequest request) {
        Resource equipment = new Resource(ResourceCategory.EQUIPMENT, UUID.randomUUID());
        equipment.setStatus(Resource.STATUS_AVAILABLE);
        apply(request, equipment);
        return equipment;
    }

    /** Copie les champs de la requête (id, createdAt et lastRestockedAt ne changent pas). */
    public void apply(EquipmentRequest request, Resource equipment) {
        equipment.setNameOrMatricule(request.reference().trim());
        equipment.putAttribute(EQUIPMENT_TYPE, request.type().name());
        equipment.putAttribute(QUANTITY, request.quantity());
        equipment.putAttribute(LOW_STOCK_THRESHOLD, request.lowStockThreshold());
    }

    public EquipmentType type(Resource e) {
        String type = e.attribute(EQUIPMENT_TYPE);
        return type == null ? null : EquipmentType.valueOf(type);
    }

    public int quantity(Resource e) {
        return intAttribute(e, QUANTITY);
    }

    public int lowStockThreshold(Resource e) {
        return intAttribute(e, LOW_STOCK_THRESHOLD);
    }

    public void restock(Resource e, int receivedQuantity) {
        e.putAttribute(QUANTITY, quantity(e) + receivedQuantity);
        e.putAttribute(LAST_RESTOCKED_AT, Instant.now());
    }

    public EquipmentResponse toResponse(Resource e) {
        String lastRestockedAt = e.attribute(LAST_RESTOCKED_AT);
        int quantity = quantity(e);
        int threshold = lowStockThreshold(e);
        return new EquipmentResponse(e.resourceId(), type(e), e.getNameOrMatricule(), quantity, threshold,
                quantity <= threshold,
                lastRestockedAt == null ? null : Instant.parse(lastRestockedAt),
                e.getCreatedAt());
    }

    private int intAttribute(Resource e, String name) {
        String value = e.attribute(name);
        return value == null ? 0 : Integer.parseInt(value);
    }
}
