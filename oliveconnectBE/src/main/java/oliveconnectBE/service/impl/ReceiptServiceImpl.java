package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dao.ReceiptByTourRepository;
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

    public ReceiptServiceImpl(MillRepository millRepository, ReceiptByMillDayRepository byMillDayRepository,
                              ReceiptByTourRepository byTourRepository, ReceiptMapper mapper,
                              TourService tourService, ResourceStore resources) {
        this.millRepository = millRepository;
        this.byMillDayRepository = byMillDayRepository;
        this.byTourRepository = byTourRepository;
        this.mapper = mapper;
        this.tourService = tourService;
        this.resources = resources;
    }

    @Override
    public ReceiptResponse register(ReceiptRequest request, UUID receivedBy) {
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
        mill.setAvailableCapacityKg(Math.max(0, mill.getAvailableCapacityKg() - request.weightKg()));
        mill.setCapacityUpdatedAt(receivedAt);
        millRepository.save(mill);

        return mapper.toResponse(byMillDay);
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
                    tour.teamLeaderName(), tour.harvestedQuantityKg(), tour.resourcesSummary(),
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

    private record Candidate(UUID tourId, String status, Instant scheduledDate, String teamLeaderName,
                             Integer harvestedQuantityKg, String resourcesSummary, List<UUID> benneIds) { }
}