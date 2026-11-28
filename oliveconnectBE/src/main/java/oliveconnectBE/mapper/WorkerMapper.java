package oliveconnectBE.mapper;

import oliveconnectBE.dto.WorkerRequest;
import oliveconnectBE.dto.WorkerResponse;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import org.springframework.stereotype.Component;

import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.PHONE;
import static oliveconnectBE.entities.ResourceAttributes.SPECIALTY;

@Component
public class WorkerMapper {

    public Resource toEntity(WorkerRequest request) {
        Resource worker = new Resource(ResourceCategory.WORKER, UUID.randomUUID());
        worker.setStatus(ResourceStatusMapper.toStatus(request.available(), true));
        apply(request, worker);
        return worker;
    }

    /** Copie les champs de la requête sur la ressource (id et createdAt ne changent pas). */
    public void apply(WorkerRequest request, Resource worker) {
        worker.setNameOrMatricule(request.fullName().trim());
        worker.putAttribute(PHONE, request.phone().trim());
        worker.putAttribute(SPECIALTY, request.skill().trim());
        if (request.available() != null) {
            worker.setStatus(ResourceStatusMapper.toStatus(request.available(), true));
        }
    }

    public WorkerResponse toResponse(Resource w) {
        return new WorkerResponse(w.resourceId(), w.getNameOrMatricule(), w.attribute(PHONE),
                w.attribute(SPECIALTY), w.available(), w.getCreatedAt());
    }
}
