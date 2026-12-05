package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.events.BusinessEventTracker;
import oliveconnectBE.entities.ReceiptByMillDayKey;
import oliveconnectBE.entities.enums.ReceiptStatus;
import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dao.ReceiptByTourRepository;
import oliveconnectBE.dto.PressoirDtos;
import oliveconnectBE.dto.ReceivableBenneResponse;
import oliveconnectBE.dto.ReceivableTourResponse;
import oliveconnectBE.dto.ReceiptRequest;
import oliveconnectBE.dto.ReceiptResponse;
import oliveconnectBE.dto.TourResponse;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.ReceiptByTour;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.mapper.ReceiptMapper;
import oliveconnectBE.service.interfaces.ReceiptService;
import oliveconnectBE.service.interfaces.TourService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import oliveconnectBE.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.CAPACITY_TONS;

@Service
public class ReceiptServiceImpl implements ReceiptService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptServiceImpl.class);
    private static final int MAX_RECEIVABLE_TOURS = 30;

    private final MillRepository millRepository;
    private final ReceiptByMillDayRepository byMillDayRepository;
    private final ReceiptByTourRepository byTourRepository;
    private final ReceiptMapper mapper;
    private final TourService tourService;           // contrat d'Eya Dammak : on appelle son interface de service
    private final ResourceStore resources;
    private final PressoirLinkService pressoirLinks;
    private final NotificationService notifications;
    private final BusinessEventTracker tracker;

    public ReceiptServiceImpl(MillRepository millRepository, ReceiptByMillDayRepository byMillDayRepository,
                              ReceiptByTourRepository byTourRepository, ReceiptMapper mapper,
                              TourService tourService, ResourceStore resources,
                              PressoirLinkService pressoirLinks, NotificationService notifications,
                              BusinessEventTracker tracker) {
        this.pressoirLinks = pressoirLinks;
        this.notifications = notifications;
        this.tracker = tracker;
        this.millRepository = millRepository;
        this.byMillDayRepository = byMillDayRepository;
        this.byTourRepository = byTourRepository;
        this.mapper = mapper;
        this.tourService = tourService;
        this.resources = resources;
    }

    /** Réception enregistrée et capacité du pressoir avant/après. */
    private record Stored(ReceiptByMillDay row, Mill mill, double capacityBefore) { }

    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public ReceiptResponse register(ReceiptRequest request, UUID receivedBy) {
        Stored stored = store(request, receivedBy);
        tracker.receiptRecorded(new BusinessEventTracker.ReceiptInfo(stored.row().getKey().getReceiptId(),
                stored.mill().getId(), stored.mill().getName(), request.tourId(), null, null, List.of(),
                request.weightKg(), request.quality(), request.acidityPercent(), stored.capacityBefore(),
                stored.mill().getAvailableCapacityKg(), false));
        return mapper.toResponse(stored.row());
    }

    private Stored store(ReceiptRequest request, UUID receivedBy) {
        Mill mill = millRepository.findById(request.millId())
                .orElseThrow(() -> new ResourceNotFoundException("Pressoir introuvable : " + request.millId()));
        if (!mill.isActive()) {
            throw new IllegalArgumentException("Ce pressoir est inactif : réception impossible.");
        }

        UUID receiptId = UUID.randomUUID();
        Instant receivedAt = Instant.now();
        LocalDate day = LocalDate.ofInstant(receivedAt, ResourceTime.ZONE);

        // Une réception est écrite dans une table par requête : par pressoir et jour, et par tournée.
        ReceiptByMillDay byMillDay = mapper.toByMillDay(receiptId, receivedAt, day, receivedBy, request);
        byMillDayRepository.save(byMillDay);
        if (request.tourId() != null) {
            byTourRepository.save(mapper.toByTour(receiptId, receivedAt, receivedBy, request));
        }

        // La capacité disponible diminue du poids reçu (jamais en dessous de zéro).
        double capacityBefore = mill.getAvailableCapacityKg();
        mill.setAvailableCapacityKg(Math.max(0, mill.getAvailableCapacityKg() - request.weightKg()));
        mill.setCapacityUpdatedAt(receivedAt);
        millRepository.save(mill);

        return new Stored(byMillDay, mill, capacityBefore);
    }

    /** Chaque pressoir (catalogue unifié) avec les tournées planifiées, en cours ou terminées qui lui sont destinées. */
    @Override
    public List<PressoirDtos.PressoirOverview> pressoirOverview() {
        pressoirLinks.sync();
        List<TourResponse> tours = tourService.findAll().stream()
                .filter(t -> t.pressoirId() != null)
                .toList();
        return millRepository.findAll().stream()
                .sorted(Comparator.comparing(Mill::getName, String.CASE_INSENSITIVE_ORDER))
                .map(mill -> new PressoirDtos.PressoirOverview(mill.getId(), mill.getName(), mill.getLocation(),
                        mill.getDailyCapacityKg(), mill.getAvailableCapacityKg(), mill.isActive(),
                        tours.stream()
                                .filter(t -> mill.getId().equals(t.pressoirId()))
                                .sorted(Comparator.comparing(TourResponse::scheduledDate,
                                        Comparator.nullsLast(Comparator.reverseOrder())))
                                .map(this::pressoirTour)
                                .toList()))
                .toList();
    }

    private PressoirDtos.PressoirTour pressoirTour(TourResponse tour) {
        List<ReceiptByTour> receipts = byTourRepository.findByTour(tour.id());
        double received = receipts.stream().mapToDouble(ReceiptByTour::getWeightKg).sum();
        ReceiptByTour receipt = receipts.isEmpty() ? null : receipts.get(0);
        double estimated = tour.harvestRequests() == null ? 0 : tour.harvestRequests().stream()
                .mapToDouble(r -> r.estimatedQuantityKg() == null ? 0 : r.estimatedQuantityKg()).sum();
        double benneCapacityKg = 0;
        for (UUID benneId : tour.benneIds() == null ? List.<UUID>of() : tour.benneIds()) {
            try {
                String tons = resources.getOrThrow(ResourceCategory.BENNE, benneId, "Benne introuvable : ").attribute(CAPACITY_TONS);
                if (tons != null) benneCapacityKg += Double.parseDouble(tons) * 1000;
            } catch (RuntimeException ignored) { /* benne supprimée ou capacité absente */ }
        }
        Double fillRate = received > 0 && benneCapacityKg > 0 ? Math.min(1.5, received / benneCapacityKg) : null;
        return new PressoirDtos.PressoirTour(tour.id(), tour.scheduledDate(), tour.teamLeaderName(), estimated,
                harvestedKg(tour), received, fillRate, tour.status(), receipt != null,
                receipt == null ? null : receipt.effectiveStatus(), receipt == null ? null : receipt.getStatusReason(),
                receipt == null ? null : receipt.getQuality(), receipt == null ? null : receipt.getAcidityPercent());
    }

    /**
     * Réception d'une tournée : enregistre la pesée et la qualité, clôture la tournée si elle est encore en cours
     * (l'agriculteur voit alors « Livrée au pressoir ») et met à jour la capacité disponible communiquée.
     */
    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public ReceiptResponse receiveTour(UUID tourId, PressoirDtos.PressoirReceptionRequest request, UUID receivedBy) {
        TourResponse tour = tourService.findAll().stream()
                .filter(t -> t.id().equals(tourId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Tournée introuvable : " + tourId));
        if (tour.status() != TourStatus.IN_PROGRESS && tour.status() != TourStatus.COMPLETED) {
            throw new IllegalArgumentException("La tournée n'est pas encore arrivée : elle doit être en cours ou terminée.");
        }
        if (tour.pressoirId() == null) {
            throw new IllegalArgumentException("Aucun pressoir de destination n'est défini pour cette tournée.");
        }
        if (!byTourRepository.findByTour(tourId).isEmpty()) {
            throw new IllegalArgumentException("La réception de cette tournée a déjà été enregistrée.");
        }
        pressoirLinks.sync();
        String reference = "TOURNÉE-" + tourId.toString().substring(0, 8).toUpperCase();
        Stored stored = store(new ReceiptRequest(tour.pressoirId(), tourId, reference, request.weightKg(),
                request.quality(), request.acidityPercent(), request.notes()), receivedBy);
        ReceiptResponse receipt = mapper.toResponse(stored.row());

        boolean closesTour = tour.status() == TourStatus.IN_PROGRESS;
        if (closesTour) {
            tourService.completeAtMill(tourId, (int) Math.round(request.weightKg()), request.notes());
        }
        Mill mill = stored.mill();
        if (request.availableCapacityKg() != null) {
            mill.setAvailableCapacityKg(Math.min(mill.getDailyCapacityKg(), request.availableCapacityKg()));
            mill.setCapacityUpdatedAt(Instant.now());
            millRepository.save(mill);
        }
        // Un seul événement pour la réception (poids, qualité, acidité, capacité, clôture éventuelle) :
        // il notifie le responsable de collecte et alimente l'historique de la tournée et de ses demandes.
        tracker.receiptRecorded(new BusinessEventTracker.ReceiptInfo(stored.row().getKey().getReceiptId(),
                mill.getId(), mill.getName(), tourId, tour.scheduledDate(), tour.teamLeaderName(),
                tour.harvestRequestIds() == null ? List.of() : tour.harvestRequestIds(), request.weightKg(),
                request.quality(), request.acidityPercent(), stored.capacityBefore(), mill.getAvailableCapacityKg(),
                closesTour));
        String day = tour.scheduledDate() == null ? "" : java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
                .format(tour.scheduledDate().atZone(ResourceTime.ZONE));
        (tour.harvestRequests() == null ? List.<oliveconnectBE.dto.HarvestRequestResponse>of() : tour.harvestRequests())
                .stream()
                .map(oliveconnectBE.dto.HarvestRequestResponse::farmerId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .forEach(farmerId -> notifications.notifyUser(farmerId, "Olives réceptionnées au pressoir",
                        "Les olives de la tournée du " + day + " ont été réceptionnées et pesées au pressoir avec succès.",
                        "TOUR_RECEIVED", tourId));
        notifications.notifyUser(tour.teamLeaderId(), "Livraison réceptionnée",
                "Votre tournée du " + day + " a été réceptionnée au pressoir"
                        + (tour.pressoirName() != null ? " " + tour.pressoirName() : "") + " : "
                        + Math.round(request.weightKg()) + " kg pesés"
                        + (request.quality() != null ? ", qualité " + qualityLabel(request.quality()) : "") + ".",
                "TOUR_RECEIVED", tourId);
        return receipt;
    }

    /**
     * Cycle de vie d'une réception : RECEIVED (modifiable) → VALIDATED | REFUSED → CLOSED (définitive).
     * Les deux tables de réception sont mises à jour ; une correction du poids ajuste la capacité du pressoir.
     */
    @Override
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_STATS, CacheConfig.ADMIN_STATS}, allEntries = true)
    public ReceiptResponse updateTourReceipt(UUID tourId, PressoirDtos.ReceiptUpdateRequest request, UUID actorId) {
        ReceiptByTour receipt = byTourRepository.findByTour(tourId).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Aucune réception enregistrée pour cette tournée."));
        ReceiptByTour before = snapshot(receipt);
        ReceiptStatus status = receipt.effectiveStatus();
        if (status == ReceiptStatus.CLOSED) {
            throw new IllegalArgumentException("Cette réception est clôturée : elle ne peut plus être modifiée.");
        }
        switch (request.action()) {
            case UPDATE -> applyCorrection(receipt, request);
            case VALIDATE -> {
                if (status == ReceiptStatus.VALIDATED) throw new IllegalArgumentException("La réception est déjà validée.");
                receipt.setStatus(ReceiptStatus.VALIDATED);
                receipt.setStatusReason(null);
            }
            case REFUSE -> {
                if (request.reason() == null || request.reason().isBlank()) {
                    throw new IllegalArgumentException("Indiquez le motif du refus.");
                }
                if (status == ReceiptStatus.REFUSED) throw new IllegalArgumentException("La réception est déjà refusée.");
                receipt.setStatus(ReceiptStatus.REFUSED);
                receipt.setStatusReason(request.reason().trim());
            }
            case CLOSE -> {
                if (status != ReceiptStatus.VALIDATED && status != ReceiptStatus.REFUSED) {
                    throw new IllegalArgumentException("Validez ou refusez la réception avant de la clôturer.");
                }
                receipt.setStatus(ReceiptStatus.CLOSED);
            }
        }
        receipt.setUpdatedAt(Instant.now());
        receipt.setUpdatedBy(actorId);
        byTourRepository.save(receipt);
        syncMillDay(receipt);
        if (receipt.getWeightKg() != before.getWeightKg()) adjustCapacity(receipt.getMillId(), receipt.getWeightKg() - before.getWeightKg());

        TourResponse tour = tourService.findAll().stream().filter(t -> t.id().equals(tourId)).findFirst().orElse(null);
        String millName = millRepository.findById(receipt.getMillId()).map(Mill::getName).orElse(null);
        tracker.receiptChanged(before, receipt, new BusinessEventTracker.ReceiptContext(tourId,
                tour == null ? null : tour.scheduledDate(), tour == null ? null : tour.teamLeaderId(),
                tour == null ? null : tour.teamLeaderName(),
                tour == null || tour.harvestRequests() == null ? List.of() : tour.harvestRequests().stream()
                        .map(oliveconnectBE.dto.HarvestRequestResponse::farmerId).filter(java.util.Objects::nonNull)
                        .distinct().toList(),
                tour == null || tour.harvestRequestIds() == null ? List.of() : tour.harvestRequestIds(),
                receipt.getMillId(), millName));
        return mapper.toResponse(receipt);
    }

    private static void applyCorrection(ReceiptByTour receipt, PressoirDtos.ReceiptUpdateRequest request) {
        boolean any = false;
        if (request.weightKg() != null) { receipt.setWeightKg(request.weightKg()); any = true; }
        if (request.quality() != null) { receipt.setQuality(request.quality()); any = true; }
        if (request.acidityPercent() != null) { receipt.setAcidityPercent(request.acidityPercent()); any = true; }
        if (request.notes() != null) { receipt.setNotes(request.notes().isBlank() ? null : request.notes().trim()); any = true; }
        if (!any) throw new IllegalArgumentException("Aucune valeur à corriger.");
    }

    /** Recopie l'état de la réception dans la table par pressoir et par jour. */
    private void syncMillDay(ReceiptByTour receipt) {
        Instant receivedAt = receipt.getKey().getReceivedAt();
        ReceiptByMillDayKey key = new ReceiptByMillDayKey(receipt.getMillId(),
                LocalDate.ofInstant(receivedAt, ResourceTime.ZONE), receivedAt, receipt.getKey().getReceiptId());
        ReceiptByMillDay row = byMillDayRepository.findById(key).orElseGet(() -> {
            ReceiptByMillDay created = new ReceiptByMillDay();
            created.setKey(key);
            created.setTourId(receipt.getKey().getTourId());
            created.setBenneReference(receipt.getBenneReference());
            created.setReceivedBy(receipt.getReceivedBy());
            return created;
        });
        row.setWeightKg(receipt.getWeightKg());
        row.setQuality(receipt.getQuality());
        row.setAcidityPercent(receipt.getAcidityPercent());
        row.setNotes(receipt.getNotes());
        row.setStatus(receipt.getStatus());
        row.setStatusReason(receipt.getStatusReason());
        row.setUpdatedAt(receipt.getUpdatedAt());
        row.setUpdatedBy(receipt.getUpdatedBy());
        byMillDayRepository.save(row);
    }

    /** Une correction de poids rend ou consomme la différence de capacité (bornée entre 0 et la capacité journalière). */
    private void adjustCapacity(UUID millId, double deltaKg) {
        millRepository.findById(millId).ifPresent(mill -> {
            double next = Math.max(0, Math.min(mill.getDailyCapacityKg(), mill.getAvailableCapacityKg() - deltaKg));
            mill.setAvailableCapacityKg(next);
            mill.setCapacityUpdatedAt(Instant.now());
            millRepository.save(mill);
        });
    }

    private static ReceiptByTour snapshot(ReceiptByTour r) {
        ReceiptByTour c = new ReceiptByTour();
        c.setKey(r.getKey());
        c.setMillId(r.getMillId());
        c.setBenneReference(r.getBenneReference());
        c.setWeightKg(r.getWeightKg());
        c.setQuality(r.getQuality());
        c.setAcidityPercent(r.getAcidityPercent());
        c.setNotes(r.getNotes());
        c.setReceivedBy(r.getReceivedBy());
        c.setStatus(r.getStatus());
        c.setStatusReason(r.getStatusReason());
        c.setUpdatedAt(r.getUpdatedAt());
        c.setUpdatedBy(r.getUpdatedBy());
        return c;
    }

    private static String qualityLabel(oliveconnectBE.entities.enums.ReceiptQuality quality) {
        return switch (quality) {
            case EXCELLENT -> "excellente";
            case GOOD -> "bonne";
            case AVERAGE -> "moyenne";
            case POOR -> "faible";
        };
    }

    @Override
    public List<ReceiptResponse> findByMillAndDay(UUID millId, LocalDate day) {
        return byMillDayRepository.findByMillAndDay(millId, day).stream()
                .sorted(Comparator.comparing((ReceiptByMillDay r) -> r.getKey().getReceivedAt()).reversed())
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public List<ReceiptResponse> findByTour(UUID tourId) {
        return byTourRepository.findByTour(tourId).stream()
                .map(mapper::toResponse)
                .toList();
    }

    /**
     * Tournées démarrées ou terminées (les plus récentes d'abord), avec leurs bennes et le poids déjà reçu.
     * Les tournées viennent du TourService d'Eya Dammak ; les bennes et les réceptions sont les nôtres.
     */
    @Override
    public List<ReceivableTourResponse> findReceivableTours() {
        List<Candidate> candidates = new ArrayList<>();
        for (TourResponse tour : tourService.findAll()) {
            if (tour.status() != TourStatus.IN_PROGRESS && tour.status() != TourStatus.COMPLETED) continue;
            candidates.add(new Candidate(tour.id(), tour.status().name(), tour.scheduledDate(),
                    tour.teamLeaderName(), harvestedKg(tour), tour.resourcesSummary(),
                    tour.benneIds() == null ? List.of() : tour.benneIds()));
        }

        return candidates.stream()
                .sorted(Comparator.comparing(Candidate::scheduledDate,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(MAX_RECEIVABLE_TOURS)
                .map(this::toReceivableTour)
                .toList();
    }

    private ReceivableTourResponse toReceivableTour(Candidate c) {
        List<ReceiptByTour> received = byTourRepository.findByTour(c.tourId());
        double receivedWeight = received.stream().mapToDouble(ReceiptByTour::getWeightKg).sum();
        Set<String> receivedReferences = new HashSet<>();
        for (ReceiptByTour r : received) {
            if (r.getBenneReference() != null) receivedReferences.add(r.getBenneReference().trim().toLowerCase());
        }

        List<ReceivableBenneResponse> bennes = new ArrayList<>();
        for (UUID benneId : c.benneIds()) {
            try {
                Resource benne = resources.getOrThrow(ResourceCategory.BENNE, benneId, "Benne introuvable : ");
                String reference = benne.getNameOrMatricule();
                if (reference != null) {
                    bennes.add(new ReceivableBenneResponse(benneId, reference, benneCapacity(benne, benneId),
                            receivedReferences.contains(reference.trim().toLowerCase())));
                }
            } catch (ResourceNotFoundException ex) {
                log.warn("Benne {} illisible : {}", benneId, ex.getMessage());
            }
        }
        return new ReceivableTourResponse(c.tourId(), c.scheduledDate(), c.status(), c.teamLeaderName(),
                c.harvestedQuantityKg(), c.resourcesSummary(), receivedWeight, bennes);
    }

    private Double benneCapacity(Resource benne, UUID benneId) {
        String value = benne.attribute(CAPACITY_TONS);
        if (value == null || value.isBlank()) return null;

        try {
            double capacity = Double.parseDouble(value);
            if (capacity > 0 && Double.isFinite(capacity)) return capacity;
        } catch (NumberFormatException ex) {
            log.warn("Capacité invalide pour la benne {}.", benneId);
            return null;
        }
        log.warn("Capacité invalide pour la benne {}.", benneId);
        return null;
    }

    /** Quantité récoltée de la tournée (règle commune), en kg entiers ; null si non saisie. Jamais le poids reçu. */
    private static Integer harvestedKg(TourResponse tour) {
        return tour.harvestedKg() == null ? null : (int) Math.round(tour.harvestedKg());
    }

    private record Candidate(UUID tourId, String status, Instant scheduledDate, String teamLeaderName,
                             Integer harvestedQuantityKg, String resourcesSummary, List<UUID> benneIds) { }
}