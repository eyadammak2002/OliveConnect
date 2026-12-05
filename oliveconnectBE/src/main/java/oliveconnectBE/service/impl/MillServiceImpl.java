package oliveconnectBE.service.impl;

import oliveconnectBE.events.BusinessEventTracker;
import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dto.MillCapacityRequest;
import oliveconnectBE.dto.MillDaySummary;
import oliveconnectBE.dto.MillRequest;
import oliveconnectBE.dto.MillResponse;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.mapper.MillMapper;
import oliveconnectBE.service.interfaces.MillService;
import oliveconnectBE.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MillServiceImpl implements MillService {

    private final MillRepository millRepository;
    private final ReceiptByMillDayRepository receiptRepository;
    private final MillMapper mapper;
    private final PressoirLinkService pressoirLinks;
    private final BusinessEventTracker tracker;

    public MillServiceImpl(MillRepository millRepository, ReceiptByMillDayRepository receiptRepository,
                           MillMapper mapper,
                           PressoirLinkService pressoirLinks, BusinessEventTracker tracker) {
        this.pressoirLinks = pressoirLinks;
        this.tracker = tracker;
        this.millRepository = millRepository;
        this.receiptRepository = receiptRepository;
        this.mapper = mapper;
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public MillResponse create(MillRequest request) {
        Mill mill = mapper.toEntity(request);
        Instant now = Instant.now();
        mill.setId(UUID.randomUUID());
        mill.setCreatedAt(now);
        mill.setAvailableCapacityKg(mill.getDailyCapacityKg());
        mill.setCapacityUpdatedAt(now);
        if (request.active() == null) {
            mill.setActive(true);
        }
        Mill saved = millRepository.save(mill);
        pressoirLinks.upsertResourceFor(saved);
        return mapper.toResponse(saved);
    }

    private static Mill snapshot(Mill mill) {
        Mill copy = new Mill();
        copy.setId(mill.getId());
        copy.setName(mill.getName());
        copy.setLocation(mill.getLocation());
        copy.setDailyCapacityKg(mill.getDailyCapacityKg());
        copy.setAvailableCapacityKg(mill.getAvailableCapacityKg());
        copy.setActive(mill.isActive());
        return copy;
    }

    @Override
    public List<MillResponse> findAll() {
        return millRepository.findAll().stream()
                .sorted(Comparator.comparing(Mill::getName, String.CASE_INSENSITIVE_ORDER))
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public MillResponse findById(UUID id) {
        return mapper.toResponse(getOrThrow(id));
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public MillResponse update(UUID id, MillRequest request) {
        Mill mill = getOrThrow(id);
        Mill before = snapshot(mill);
        mapper.apply(request, mill);
        // La capacité disponible ne peut pas dépasser la nouvelle capacité nominale.
        if (mill.getAvailableCapacityKg() > mill.getDailyCapacityKg()) {
            mill.setAvailableCapacityKg(mill.getDailyCapacityKg());
            mill.setCapacityUpdatedAt(Instant.now());
        }
        Mill saved = millRepository.save(mill);
        pressoirLinks.upsertResourceFor(saved);
        tracker.millSaved(before, saved);
        return mapper.toResponse(saved);
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public void delete(UUID id) {
        millRepository.delete(getOrThrow(id));
    }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.ADMIN_STATS}, allEntries = true)
    public MillResponse updateCapacity(UUID id, MillCapacityRequest request) {
        Mill mill = getOrThrow(id);
        if (request.availableCapacityKg() > mill.getDailyCapacityKg()) {
            throw new IllegalArgumentException("La capacité disponible ne peut pas dépasser la capacité journalière ("
                    + mill.getDailyCapacityKg() + " kg).");
        }
        Mill before = snapshot(mill);
        mill.setAvailableCapacityKg(request.availableCapacityKg());
        mill.setCapacityUpdatedAt(Instant.now());
        Mill saved = millRepository.save(mill);
        tracker.millSaved(before, saved);
        return mapper.toResponse(saved);
    }

    @Override
    public MillDaySummary summary(UUID id, LocalDate date) {
        Mill mill = getOrThrow(id);
        List<ReceiptByMillDay> rows = receiptRepository.findByMillAndDay(id, date);
        double total = rows.stream().mapToDouble(ReceiptByMillDay::getWeightKg).sum();
        Map<ReceiptQuality, Double> byQuality = rows.stream()
                .filter(r -> r.getQuality() != null)
                .collect(Collectors.groupingBy(ReceiptByMillDay::getQuality,
                        () -> new EnumMap<>(ReceiptQuality.class),
                        Collectors.summingDouble(ReceiptByMillDay::getWeightKg)));
        return new MillDaySummary(date, rows.size(), total, byQuality,
                mill.getDailyCapacityKg(), mill.getAvailableCapacityKg());
    }

    private Mill getOrThrow(UUID id) {
        return millRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pressoir introuvable : " + id));
    }
}
