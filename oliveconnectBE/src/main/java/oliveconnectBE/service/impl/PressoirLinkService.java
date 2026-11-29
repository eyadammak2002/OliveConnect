package oliveconnectBE.service.impl;

import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static oliveconnectBE.entities.ResourceAttributes.ADDRESS;
import static oliveconnectBE.entities.ResourceAttributes.DAILY_CAPACITY_KG;

/**
 * Relie les deux catalogues de pressoirs par un identifiant commun :
 * - les pressoirs « ressources » (partition PRESSOIR de {@code resources}), destination des tournées ;
 * - les fiches {@code mills}, qui portent la capacité disponible et les réceptions.
 * Chaque pressoir existe ainsi dans les deux tables avec le même UUID : une tournée vers le pressoir X
 * est réceptionnée dans la fiche mill X.
 */
@Service
@Order(Ordered.LOWEST_PRECEDENCE)
public class PressoirLinkService implements ApplicationRunner {

    private final MillRepository millRepository;
    private final ResourceStore resources;

    public PressoirLinkService(MillRepository millRepository, ResourceStore resources) {
        this.millRepository = millRepository;
        this.resources = resources;
    }

    @Override
    public void run(ApplicationArguments args) {
        sync();
    }

    /** Crée les éléments manquants de part et d'autre (idempotent). */
    public void sync() {
        Map<UUID, Mill> mills = millRepository.findAll().stream()
                .collect(Collectors.toMap(Mill::getId, Function.identity(), (a, b) -> a));
        Map<UUID, Resource> pressoirs = resources.findAll(ResourceCategory.PRESSOIR, null).stream()
                .collect(Collectors.toMap(Resource::resourceId, Function.identity(), (a, b) -> a));

        for (Resource pressoir : pressoirs.values()) {
            if (mills.containsKey(pressoir.resourceId())) continue;
            Instant now = Instant.now();
            double capacity = parse(pressoir.attribute(DAILY_CAPACITY_KG));
            Mill mill = new Mill();
            mill.setId(pressoir.resourceId());
            mill.setName(pressoir.getNameOrMatricule());
            mill.setLocation(pressoir.attribute(ADDRESS));
            mill.setDailyCapacityKg(capacity);
            mill.setAvailableCapacityKg(capacity);
            mill.setCapacityUpdatedAt(now);
            mill.setActive(true);
            mill.setCreatedAt(now);
            millRepository.save(mill);
        }
        for (Mill mill : mills.values()) {
            if (!pressoirs.containsKey(mill.getId())) upsertResourceFor(mill);
        }
    }

    /** Crée ou met à jour le pressoir « ressource » correspondant à une fiche mill. */
    public void upsertResourceFor(Mill mill) {
        Resource pressoir = resources.findAll(ResourceCategory.PRESSOIR, null).stream()
                .filter(r -> mill.getId().equals(r.resourceId()))
                .findFirst()
                .orElse(null);
        boolean created = pressoir == null;
        if (created) pressoir = new Resource(ResourceCategory.PRESSOIR, mill.getId());
        pressoir.setNameOrMatricule(mill.getName());
        pressoir.setStatus(mill.isActive() ? Resource.STATUS_AVAILABLE : Resource.STATUS_UNAVAILABLE);
        if (mill.getLocation() != null) pressoir.putAttribute(ADDRESS, mill.getLocation());
        pressoir.putAttribute(DAILY_CAPACITY_KG, Math.round(mill.getDailyCapacityKg()));
        if (created) resources.create(pressoir); else resources.save(pressoir);
    }

    private static double parse(String value) {
        try {
            return value == null ? 0 : Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
