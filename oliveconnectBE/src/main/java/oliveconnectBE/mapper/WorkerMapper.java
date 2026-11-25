package oliveconnectBE.mapper;

import oliveconnectBE.dto.WorkerRequest;
import oliveconnectBE.dto.WorkerResponse;
import oliveconnectBE.entities.Worker;
import org.springframework.stereotype.Component;

@Component
public class WorkerMapper {

    public Worker toEntity(WorkerRequest request) {
        Worker worker = new Worker();
        apply(request, worker);
        return worker;
    }

    /** Copie les champs de la requête sur l'entité (id et createdAt ne changent pas). */
    public void apply(WorkerRequest request, Worker worker) {
        worker.setFullName(request.fullName().trim());
        worker.setPhone(request.phone().trim());
        worker.setSkill(request.skill().trim());
        if (request.available() != null) {
            worker.setAvailable(request.available());
        }
    }

    public WorkerResponse toResponse(Worker w) {
        return new WorkerResponse(w.getId(), w.getFullName(), w.getPhone(), w.getSkill(),
                w.isAvailable(), w.getCreatedAt());
    }
}
