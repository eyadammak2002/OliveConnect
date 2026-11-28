package oliveconnectBE.service.impl;

import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.ADDRESS;
import static oliveconnectBE.entities.ResourceAttributes.DAILY_CAPACITY_KG;
import static oliveconnectBE.entities.ResourceAttributes.LATITUDE;
import static oliveconnectBE.entities.ResourceAttributes.LONGITUDE;

/**
 * Catalogue initial des pressoirs (partition PRESSOIR de la table resources), créé uniquement si
 * aucun pressoir n'existe encore. Désactivable avec {@code app.tours.seed-pressoirs=false}.
 */
@Component
public class PressoirCatalogInitializer implements ApplicationRunner {

    private record Seed(String name, String address, double latitude, double longitude, int dailyCapacityKg) {}

    private static final List<Seed> SEEDS = List.of(
            new Seed("Pressoir Sfax Sud", "Route de Gabès, Sfax", 34.7055, 10.7120, 12000),
            new Seed("Pressoir Sfax Nord", "Route de Tunis, Sakiet Ezzit", 34.8020, 10.7560, 9000),
            new Seed("Pressoir El Jem", "El Jem, Mahdia", 35.2960, 10.7120, 7000));

    private final ResourceStore resources;
    private final boolean enabled;

    public PressoirCatalogInitializer(ResourceStore resources,
                                      @Value("${app.tours.seed-pressoirs:true}") boolean enabled) {
        this.resources = resources;
        this.enabled = enabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled || !resources.findAll(ResourceCategory.PRESSOIR, null).isEmpty()) return;
        for (Seed seed : SEEDS) {
            Resource pressoir = new Resource(ResourceCategory.PRESSOIR, UUID.randomUUID());
            pressoir.setNameOrMatricule(seed.name());
            pressoir.setStatus(Resource.STATUS_AVAILABLE);
            pressoir.putAttribute(ADDRESS, seed.address());
            pressoir.putAttribute(LATITUDE, seed.latitude());
            pressoir.putAttribute(LONGITUDE, seed.longitude());
            pressoir.putAttribute(DAILY_CAPACITY_KG, seed.dailyCapacityKg());
            resources.create(pressoir);
        }
    }
}
