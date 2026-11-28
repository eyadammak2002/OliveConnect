package oliveconnectBE.mapper;

import oliveconnectBE.dto.BenneRequest;
import oliveconnectBE.dto.BenneResponse;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import org.springframework.stereotype.Component;

import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.BENNE_TYPE;
import static oliveconnectBE.entities.ResourceAttributes.CAPACITY_TONS;
import static oliveconnectBE.entities.ResourceAttributes.REGISTRATION_NUMBER;

@Component
public class BenneMapper {

    public Resource toEntity(BenneRequest request) {
        Resource benne = new Resource(ResourceCategory.BENNE, UUID.randomUUID());
        benne.setStatus(ResourceStatusMapper.toStatus(request.available(), true));
        apply(benne, request);
        return benne;
    }

    public void apply(Resource benne, BenneRequest request) {
        benne.setNameOrMatricule(request.reference().trim());
        benne.putAttribute(BENNE_TYPE, request.type().trim());
        benne.putAttribute(CAPACITY_TONS, request.capacity());
        benne.putAttribute(REGISTRATION_NUMBER, ResourceStatusMapper.trim(request.registrationNumber()));
        if (request.available() != null) {
            benne.setStatus(ResourceStatusMapper.toStatus(request.available(), true));
        }
    }

    public BenneResponse toResponse(Resource benne) {
        String capacity = benne.attribute(CAPACITY_TONS);
        return new BenneResponse(
                benne.resourceId(),
                benne.getNameOrMatricule(),
                benne.attribute(BENNE_TYPE),
                capacity == null ? null : Double.valueOf(capacity),
                benne.attribute(REGISTRATION_NUMBER),
                benne.available(),
                benne.getCreatedAt());
    }
}
