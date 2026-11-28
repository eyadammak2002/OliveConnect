package oliveconnectBE.mapper;

import oliveconnectBE.dto.MillRequest;
import oliveconnectBE.dto.MillResponse;
import oliveconnectBE.entities.Mill;
import org.springframework.stereotype.Component;

@Component
public class MillMapper {

    public Mill toEntity(MillRequest request) {
        Mill mill = new Mill();
        apply(request, mill);
        return mill;
    }

    /** Copie les champs de la fiche (id, capacité disponible et dates ne changent pas ici). */
    public void apply(MillRequest request, Mill mill) {
        mill.setName(request.name().trim());
        mill.setLocation(request.location().trim());
        mill.setDailyCapacityKg(request.dailyCapacityKg());
        if (request.active() != null) {
            mill.setActive(request.active());
        }
    }

    public MillResponse toResponse(Mill m) {
        return new MillResponse(m.getId(), m.getName(), m.getLocation(), m.getDailyCapacityKg(),
                m.getAvailableCapacityKg(), m.getCapacityUpdatedAt(), m.isActive(), m.getCreatedAt());
    }
}
