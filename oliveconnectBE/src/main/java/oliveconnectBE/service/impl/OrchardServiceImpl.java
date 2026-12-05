package oliveconnectBE.service.impl;

import oliveconnectBE.events.BusinessEventTracker;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.entities.User;
import oliveconnectBE.dto.OrchardRequest;
import oliveconnectBE.dto.OrchardResponse;
import oliveconnectBE.dto.PublicOrchardResponse;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.OrchardService;
import oliveconnectBE.service.interfaces.OliveVarietyService;
import oliveconnectBE.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class OrchardServiceImpl implements OrchardService {

    private final OrchardRepository orchardRepository;
    private final OliveVarietyService oliveVarietyService;
    private final UserRepository userRepository;
    private final BusinessEventTracker tracker;

    public OrchardServiceImpl(OrchardRepository orchardRepository, OliveVarietyService oliveVarietyService,
                              UserRepository userRepository, BusinessEventTracker tracker) {
        this.orchardRepository = orchardRepository;
        this.oliveVarietyService = oliveVarietyService;
        this.userRepository = userRepository;
        this.tracker = tracker;
    }

    @Override
    public List<OrchardResponse> findMine(UUID farmerId) {
        return orchardRepository.findByFarmerId(farmerId).stream()
                .sorted(Comparator.comparing(Orchard::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.PUBLIC_ORCHARDS, key = "'all'")
    public List<PublicOrchardResponse> findPublic() {
        return orchardRepository.findAll().stream()
                .filter(orchard -> orchard.getOrchardStatus() != oliveconnectBE.entities.enums.OrchardStatus.INACTIVE)
                .sorted(Comparator.comparing(Orchard::getGovernorate, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Orchard::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(orchard -> new PublicOrchardResponse(
                        orchard.getName(),
                        orchard.getGovernorate(),
                        orchard.getDelegation(),
                        orchard.getArea(),
                        orchard.getOliveVarieties(),
                        orchard.getOliveTreeCount(),
                        orchard.getMaturityStatus(),
                        orchard.getOrchardStatus(),
                        approximate(orchard.getLatitude()),
                        approximate(orchard.getLongitude())))
                .toList();
    }

    /** Arrondi à 2 décimales (~1 km) pour ne pas exposer la position exacte d'une parcelle. */
    private static Double approximate(Double coordinate) {
        return coordinate == null ? null : Math.round(coordinate * 100.0) / 100.0;
    }

    @Override
    public long countByFarmer(UUID farmerId) {
        return orchardRepository.countByFarmerId(farmerId);
    }

    @Override
    public OrchardResponse findMine(UUID farmerId, UUID orchardId) {
        return toResponse(getOwned(farmerId, orchardId));
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.PUBLIC_ORCHARDS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public OrchardResponse create(UUID farmerId, OrchardRequest request) {
        Instant now = Instant.now();
        Orchard orchard = new Orchard();
        orchard.setKey(new OrchardKey(farmerId, UUID.randomUUID()));
        apply(orchard, request, null);
        orchard.setFarmerName(userRepository.findById(farmerId).map(User::getFullName).orElse(null));
        orchard.setCreatedAt(now);
        orchard.setUpdatedAt(now);
        Orchard saved = orchardRepository.save(orchard);
        tracker.orchardSaved(null, saved);
        return toResponse(saved);
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.PUBLIC_ORCHARDS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public OrchardResponse update(UUID farmerId, UUID orchardId, OrchardRequest request) {
        Orchard orchard = getOwned(farmerId, orchardId);
        Orchard before = tracker.isTracking() ? orchardRepository.findById(orchard.getKey()).orElse(null) : null;
        apply(orchard, request, orchard.getOliveVarieties());
        if (orchard.getFarmerName() == null) {
            orchard.setFarmerName(userRepository.findById(farmerId).map(User::getFullName).orElse(null));
        }
        orchard.setUpdatedAt(Instant.now());
        Orchard saved = orchardRepository.save(orchard);
        tracker.orchardSaved(before, saved);
        return toResponse(saved);
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.PUBLIC_ORCHARDS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public void delete(UUID farmerId, UUID orchardId) {
        Orchard orchard = getOwned(farmerId, orchardId);
        orchardRepository.delete(orchard);
        tracker.orchardSaved(orchard, null);
    }

    private Orchard getOwned(UUID farmerId, UUID orchardId) {
        return orchardRepository.findById(new OrchardKey(farmerId, orchardId))
                .orElseThrow(() -> new ResourceNotFoundException("Verger introuvable."));
    }

    private void apply(Orchard orchard, OrchardRequest request, String existingVarieties) {
        orchard.setName(request.name().trim());
        orchard.setGovernorate(request.governorate().trim());
        orchard.setDelegation(request.delegation().trim());
        orchard.setAddress(request.address().trim());
        orchard.setLatitude(request.latitude());
        orchard.setLongitude(request.longitude());
        orchard.setArea(request.area());
        String selectedVarieties = String.join(", ",
                oliveVarietyService.resolveActiveLabels(request.oliveVarieties()));
        String legacyVarieties = existingVarieties == null ? "" : Arrays.stream(existingVarieties.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty()
                        && (!oliveVarietyService.isKnownLabel(value) || !oliveVarietyService.isActiveLabel(value)))
                .collect(Collectors.joining(", "));
        // Référence étendue : libellés des variétés du catalogue, copiés pour éviter une lecture de olive_varieties.
        orchard.setOliveVarietyName(selectedVarieties);
        orchard.setOliveVarieties(legacyVarieties.isEmpty()
                ? selectedVarieties
                : selectedVarieties + ", " + legacyVarieties);
        orchard.setOliveTreeCount(request.oliveTreeCount());
        orchard.setOrchardStatus(request.orchardStatus());
        orchard.setMaturityStatus(request.maturityStatus());
    }

    private OrchardResponse toResponse(Orchard orchard) {
        return new OrchardResponse(
                orchard.getKey().getId(),
                orchard.getKey().getFarmerId(),
                orchard.getName(),
                orchard.getGovernorate(),
                orchard.getDelegation(),
                orchard.getAddress(),
                orchard.getLatitude(),
                orchard.getLongitude(),
                orchard.getArea(),
                orchard.getOliveVarieties(),
                orchard.getOliveTreeCount(),
                orchard.getOrchardStatus(),
                orchard.getMaturityStatus(),
                orchard.getCreatedAt(),
                orchard.getUpdatedAt());
    }
}
