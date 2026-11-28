package oliveconnectBE.mapper;

import oliveconnectBE.dto.TractorRequest;
import oliveconnectBE.dto.TractorResponse;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import org.springframework.stereotype.Component;

import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.BRAND;
import static oliveconnectBE.entities.ResourceAttributes.MODEL;
import static oliveconnectBE.entities.ResourceAttributes.REGISTRATION_NUMBER;

@Component
public class TractorMapper {

    public Resource toEntity(TractorRequest request) {
        Resource tractor = new Resource(ResourceCategory.TRACTOR, UUID.randomUUID());
        tractor.setStatus(ResourceStatusMapper.toStatus(request.available(), true));
        apply(request, tractor);
        return tractor;
    }

    public void apply(TractorRequest request, Resource tractor) {
        tractor.setNameOrMatricule(request.reference().trim());
        tractor.putAttribute(BRAND, request.brand().trim());
        tractor.putAttribute(MODEL, request.model().trim());
        tractor.putAttribute(REGISTRATION_NUMBER, ResourceStatusMapper.trim(request.registrationNumber()));
        if (request.available() != null) {
            tractor.setStatus(ResourceStatusMapper.toStatus(request.available(), true));
        }
    }

    public TractorResponse toResponse(Resource tractor) {
        return new TractorResponse(
                tractor.resourceId(),
                tractor.getNameOrMatricule(),
                tractor.attribute(BRAND),
                tractor.attribute(MODEL),
                tractor.attribute(REGISTRATION_NUMBER),
                tractor.available(),
                tractor.getCreatedAt());
    }
}
