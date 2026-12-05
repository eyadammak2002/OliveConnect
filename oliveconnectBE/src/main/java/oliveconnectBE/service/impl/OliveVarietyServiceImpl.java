package oliveconnectBE.service.impl;

import oliveconnectBE.dao.OliveVarietyRepository;
import oliveconnectBE.dto.OliveVarietyRequest;
import oliveconnectBE.dto.OliveVarietyResponse;
import oliveconnectBE.entities.OliveVariety;
import oliveconnectBE.exception.DuplicateOliveVarietyException;
import oliveconnectBE.exception.InvalidOliveVarietyException;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.OliveVarietyService;
import oliveconnectBE.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class OliveVarietyServiceImpl implements OliveVarietyService {

    private final OliveVarietyRepository repository;

    public OliveVarietyServiceImpl(OliveVarietyRepository repository) {
        this.repository = repository;
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.OLIVE_VARIETIES, key = "'active'")
    public List<OliveVarietyResponse> findActive() {
        return repository.findAll().stream()
                .filter(OliveVariety::isActive)
                .sorted(Comparator.comparing(OliveVariety::getLabel, String.CASE_INSENSITIVE_ORDER))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.OLIVE_VARIETIES, key = "'all'")
    public List<OliveVarietyResponse> findAll() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(OliveVariety::getLabel, String.CASE_INSENSITIVE_ORDER))
                .map(this::toResponse)
                .toList();
    }

    @Override
    public List<String> resolveActiveLabels(List<UUID> ids) {
        List<UUID> uniqueIds = ids.stream().distinct().toList();
        List<OliveVariety> varieties = uniqueIds.stream()
                .map(id -> repository.findById(id).orElseThrow(InvalidOliveVarietyException::new))
                .filter(OliveVariety::isActive)
                .toList();
        if (varieties.size() != uniqueIds.size()) {
            throw new InvalidOliveVarietyException();
        }
        return varieties.stream().map(OliveVariety::getLabel).toList();
    }

    @Override
    public boolean isActiveLabel(String label) {
        String normalized = normalize(label);
        return repository.findAll().stream()
                .anyMatch(variety -> variety.isActive() && normalize(variety.getLabel()).equals(normalized));
    }

    @Override
    public boolean isKnownLabel(String label) {
        String normalized = normalize(label);
        return repository.findAll().stream()
                .anyMatch(variety -> normalize(variety.getLabel()).equals(normalized));
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.OLIVE_VARIETIES}, allEntries = true)
    public OliveVarietyResponse create(OliveVarietyRequest request) {
        String label = request.label().trim();
        ensureUniqueLabel(label, null);
        Instant now = Instant.now();
        OliveVariety variety = new OliveVariety();
        variety.setId(UUID.randomUUID());
        variety.setLabel(label);
        variety.setActive(request.active());
        variety.setCreatedAt(now);
        variety.setUpdatedAt(now);
        return toResponse(repository.save(variety));
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.OLIVE_VARIETIES}, allEntries = true)
    public OliveVarietyResponse update(UUID id, OliveVarietyRequest request) {
        OliveVariety variety = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Variété d’olivier introuvable."));
        String label = request.label().trim();
        ensureUniqueLabel(label, id);
        variety.setLabel(label);
        variety.setActive(request.active());
        variety.setUpdatedAt(Instant.now());
        return toResponse(repository.save(variety));
    }

    private void ensureUniqueLabel(String label, UUID ignoredId) {
        String normalized = normalize(label);
        boolean duplicate = repository.findAll().stream()
                .anyMatch(existing -> !existing.getId().equals(ignoredId)
                        && normalize(existing.getLabel()).equals(normalized));
        if (duplicate) {
            throw new DuplicateOliveVarietyException(label);
        }
    }

    private String normalize(String value) {
        return Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private OliveVarietyResponse toResponse(OliveVariety variety) {
        return new OliveVarietyResponse(
                variety.getId(),
                variety.getLabel(),
                variety.isActive(),
                variety.getCreatedAt(),
                variety.getUpdatedAt());
    }
}
