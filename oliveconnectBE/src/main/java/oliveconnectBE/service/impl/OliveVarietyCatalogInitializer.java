package oliveconnectBE.service.impl;

import oliveconnectBE.dao.OliveVarietyRepository;
import oliveconnectBE.entities.OliveVariety;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Component
public class OliveVarietyCatalogInitializer implements ApplicationRunner {

    private static final List<String> INITIAL_LABELS = List.of(
            "Chemlali", "Chetoui", "Gerboui", "Jarboui",
            "Meski", "Oueslati", "Sayali", "Zalmati");

    private final OliveVarietyRepository repository;

    public OliveVarietyCatalogInitializer(OliveVarietyRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> existingLabels = repository.findAll().stream()
                .map(variety -> variety.getLabel().toLowerCase(Locale.ROOT))
                .toList();
        Instant now = Instant.now();
        INITIAL_LABELS.stream()
                .filter(label -> !existingLabels.contains(label.toLowerCase(Locale.ROOT)))
                .map(label -> createDefault(label, now))
                .forEach(repository::save);
    }

    private OliveVariety createDefault(String label, Instant now) {
        OliveVariety variety = new OliveVariety();
        variety.setId(UUID.randomUUID());
        variety.setLabel(label);
        variety.setActive(true);
        variety.setCreatedAt(now);
        variety.setUpdatedAt(now);
        return variety;
    }
}
