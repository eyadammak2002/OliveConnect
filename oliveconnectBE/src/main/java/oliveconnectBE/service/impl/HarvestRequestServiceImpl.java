package oliveconnectBE.service.impl;

import oliveconnectBE.dto.HarvestSlotDtos;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.dao.HarvestRequestLookupRepository;
import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.ReceiptByTourRepository;
import oliveconnectBE.dao.TourRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.HarvestRequestSubmission;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestKey;
import oliveconnectBE.entities.HarvestRequestLookup;
import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.HarvestRequestQueueKey;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.ReceiptByTour;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.events.BusinessEventTracker;
import oliveconnectBE.events.NotificationDetails;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.exception.HarvestRequestNotEditableException;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class HarvestRequestServiceImpl implements HarvestRequestService {

    private static final String DEFAULT_FARMER_NAME = "Agriculteur";
    private static final String DELETED_ORCHARD_NAME = "Verger supprimé";

    private final HarvestRequestRepository harvestRequestRepository;
    private final HarvestRequestLookupRepository lookupRepository;
    private final HarvestRequestQueueRepository queueRepository;
    private final OrchardRepository orchardRepository;
    private final UserRepository userRepository;
    private final TourRepository tourRepository;
    private final TourProjectionWriter tourProjectionWriter;
    private final NotificationService notificationService;
    private final BusinessEventTracker tracker;
    private final ReceiptByTourRepository receiptByTourRepository;

    public HarvestRequestServiceImpl(HarvestRequestRepository harvestRequestRepository,
                                     HarvestRequestLookupRepository lookupRepository,
                                     HarvestRequestQueueRepository queueRepository,
                                     OrchardRepository orchardRepository,
                                     UserRepository userRepository,
                                     TourRepository tourRepository,
                                     TourProjectionWriter tourProjectionWriter,
                                     NotificationService notificationService,
                                     BusinessEventTracker tracker,
                                     ReceiptByTourRepository receiptByTourRepository) {
        this.harvestRequestRepository = harvestRequestRepository;
        this.lookupRepository = lookupRepository;
        this.queueRepository = queueRepository;
        this.orchardRepository = orchardRepository;
        this.userRepository = userRepository;
        this.tourRepository = tourRepository;
        this.tourProjectionWriter = tourProjectionWriter;
        this.notificationService = notificationService;
        this.tracker = tracker;
        this.receiptByTourRepository = receiptByTourRepository;
    }

    @Override
    public List<HarvestRequestResponse> findMine(UUID farmerId) {
        return harvestRequestRepository.findByFarmerId(farmerId).stream()
                .sorted(Comparator.comparing(HarvestRequest::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .map(this::response)
                .toList();
    }

    @Override
    public List<HarvestRequestResponse> findQueue(HarvestRequestStatus status, HarvestRequestType type) {
        return queueRepository.findByScope("ALL").stream()
                .filter(row -> status == null || row.getStatus() == status)
                .filter(row -> type == null || row.getRequestType() == type)
                .sorted(Comparator.comparing((HarvestRequestQueue row) -> row.getRequestType() == HarvestRequestType.URGENT)
                        .reversed().thenComparing(row -> row.getKey().getCreatedAt(),
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::queueResponse)
                .toList();
    }

    @Override
    public List<HarvestRequestResponse> findApproved() {
        return findQueue(HarvestRequestStatus.APPROVED, null);
    }

    @Override
    public HarvestRequestResponse approve(UUID requestId) {
        HarvestRequest entity = getByRequestId(requestId);
        if (entity.getStatus() != HarvestRequestStatus.PENDING) {
            throw new IllegalArgumentException("Seules les demandes en attente peuvent être validées.");
        }
        entity.setStatus(HarvestRequestStatus.APPROVED);
        entity.setRejectionReason(null);
        entity.setUpdatedAt(Instant.now());
        entity = saveAndIndex(entity);
        notificationService.notifyUser(entity.getKey().getFarmerId(), "Demande de récolte validée",
                "Votre demande de récolte pour le verger « " + orchardName(entity) + " » a été validée par la coopérative.",
                "HARVEST_REQUEST_APPROVED", entity.getKey().getId(),
                NotificationDetails.transition(HarvestRequestStatus.PENDING, HarvestRequestStatus.APPROVED));
        return response(entity);
    }

    @Override
    public HarvestRequestResponse reject(UUID requestId, String reason) {
        HarvestRequest entity = getByRequestId(requestId);
        if (entity.getStatus() != HarvestRequestStatus.PENDING) {
            throw new IllegalArgumentException("Seules les demandes en attente peuvent être refusées.");
        }
        entity.setStatus(HarvestRequestStatus.CANCELLED);
        entity.setRejectionReason(reason == null || reason.isBlank() ? null : reason.trim());
        entity.setUpdatedAt(Instant.now());
        entity = saveAndIndex(entity);
        notificationService.notifyUser(entity.getKey().getFarmerId(), "Demande de récolte refusée",
                "Votre demande de récolte pour le verger « " + orchardName(entity) + " » a été refusée."
                        + (entity.getRejectionReason() != null ? " Motif : " + entity.getRejectionReason() + "." : ""),
                "HARVEST_REQUEST_REJECTED", entity.getKey().getId(),
                NotificationDetails.transition(HarvestRequestStatus.PENDING, HarvestRequestStatus.CANCELLED)
                        .withReason(entity.getRejectionReason()));
        return response(entity);
    }

    @Override
    public HarvestRequestResponse create(UUID farmerId, HarvestRequestSubmission request) {
        validateUrgencyReason(request);
        Orchard orchard = getOrchard(farmerId, request.orchardId());
        validatePreferredDate(request);
        validateSlot(request, null);
        Instant now = Instant.now();
        HarvestRequest entity = new HarvestRequest();
        entity.setKey(new HarvestRequestKey(farmerId, UUID.randomUUID()));
        apply(entity, request);
        applyExtendedReference(entity, orchard, farmerName(farmerId, null));
        entity.setStatus(HarvestRequestStatus.PENDING);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity = saveAndIndex(entity);
        lookupRepository.save(new HarvestRequestLookup(entity.getKey().getId(), farmerId));
        // Le responsable de collecte est notifié par le suivi des changements (BusinessEventTracker).
        return toResponse(entity);
    }

    @Override
    public HarvestRequestResponse update(UUID farmerId, UUID requestId, HarvestRequestSubmission request) {
        validateUrgencyReason(request);
        HarvestRequest entity = getOwned(farmerId, requestId);
        ensureEditable(entity);
        Orchard orchard = getOrchard(farmerId, request.orchardId());
        validatePreferredDate(request);
        validateSlot(request, requestId);
        apply(entity, request);
        applyExtendedReference(entity, orchard, farmerName(farmerId, DEFAULT_FARMER_NAME));
        entity.setUpdatedAt(Instant.now());
        entity = saveAndIndex(entity);
        notifyTeamLeader(entity.getTourId(), "Demande modifiée dans votre tournée",
            farmerLabel(entity) + " a modifié sa demande pour le verger « " + orchardName(entity) + " » (tournée du {date}"
                + (entity.getEstimatedQuantityKg() != null ? ", " + entity.getEstimatedQuantityKg() + " kg estimés" : "")
                + ").",
            "HARVEST_REQUEST_UPDATED");
        return toResponse(entity);
    }

    @Override
    public HarvestRequestResponse cancel(UUID farmerId, UUID requestId) {
        HarvestRequest entity = getOwned(farmerId, requestId);
        ensureEditable(entity);
        UUID previousTourId = entity.getTourId();
        detachFromTour(entity);
        entity.setTourId(null);
        entity.setScheduledDate(null);
        entity.setTourStatus(null);
        entity.setStatus(HarvestRequestStatus.CANCELLED);
        entity.setUpdatedAt(Instant.now());
        entity = saveAndIndex(entity);
        notifyTeamLeader(previousTourId, "Verger retiré de votre tournée",
            farmerLabel(entity) + " a annulé sa demande : le verger « " + orchardName(entity)
                + " » est retiré de votre tournée du {date}.",
            "HARVEST_REQUEST_CANCELLED");
        return toResponse(entity);
    }

    @Override
    public void refreshFarmerName(UUID farmerId, String farmerName) {
        for (HarvestRequest request : harvestRequestRepository.findByFarmerId(farmerId)) {
            if (!Objects.equals(farmerName, request.getFarmerName())) {
                request.setFarmerName(farmerName);
                saveAndIndex(request);
            }
        }
    }

    private void apply(HarvestRequest entity, HarvestRequestSubmission request) {
        entity.setOrchardId(request.orchardId());
        entity.setRequestType(request.requestType());
        entity.setPreferredDate(request.preferredDate());
        entity.setPreferredHour(request.requestType() == HarvestRequestType.PLANNED ? request.preferredHour() : null);
        entity.setEstimatedQuantityKg(request.estimatedQuantityKg());
        entity.setNotes(request.notes() == null ? null : request.notes().trim());
        entity.setUrgencyReason(request.requestType() == HarvestRequestType.URGENT
                ? request.urgencyReason().trim() : null);
    }

    /** Référence étendue : copie des attributs stables du verger et de l'agriculteur. */
    private void applyExtendedReference(HarvestRequest entity, Orchard orchard, String farmerName) {
        entity.setFarmerName(farmerName);
        entity.setOrchardName(orchard.getName());
        entity.setOliveVarietyName(orchard.getOliveVarietyName() != null
                ? orchard.getOliveVarietyName() : orchard.getOliveVarieties());
        entity.setLatitude(orchard.getLatitude());
        entity.setLongitude(orchard.getLongitude());
    }

    private void validateUrgencyReason(HarvestRequestSubmission request) {
        if (request.requestType() == HarvestRequestType.URGENT
                && (request.urgencyReason() == null || request.urgencyReason().isBlank())) {
            throw new IllegalArgumentException("Le motif est obligatoire pour une demande urgente.");
        }
    }

    private void validatePreferredDate(HarvestRequestSubmission request) {
        if (request.requestType().name().equals("PLANNED")
                && (request.preferredDate() == null
                || request.preferredDate().isBefore(LocalDate.now()))) {
            throw new IllegalArgumentException("La date prévue doit être aujourd’hui ou ultérieure.");
        }
    }

    /* ------------------------------------------------------------ créneaux 08:00-17:00 */

    static final int FIRST_HOUR = 8;
    static final int LAST_HOUR = 16; // dernier créneau : 16:00-17:00
    static final int SLOTS_PER_DAY = LAST_HOUR - FIRST_HOUR + 1;

    /** Une demande planifiée occupe son créneau tant qu'elle n'est ni annulée ni terminée. */
    private static boolean occupies(HarvestRequestQueue row) {
        return row.getRequestType() == HarvestRequestType.PLANNED
                && row.getPreferredDate() != null && row.getPreferredHour() != null
                && row.getStatus() != HarvestRequestStatus.CANCELLED
                && row.getStatus() != HarvestRequestStatus.COMPLETED;
    }

    private List<HarvestRequestQueue> occupyingRows(LocalDate from, LocalDate to) {
        return queueRepository.findByScope("ALL").stream()
                .filter(HarvestRequestServiceImpl::occupies)
                .filter(r -> !r.getPreferredDate().isBefore(from) && !r.getPreferredDate().isAfter(to))
                .toList();
    }

    /** Un créneau est passé si la date est passée, ou si c'est aujourd'hui et que l'heure est atteinte. */
    private static boolean isPast(LocalDate date, int hour) {
        LocalDate today = LocalDate.now();
        return date.isBefore(today) || (date.equals(today) && hour <= java.time.LocalTime.now().getHour());
    }

    private void validateSlot(HarvestRequestSubmission request, UUID currentRequestId) {
        if (request.requestType() != HarvestRequestType.PLANNED) return;
        Integer hour = request.preferredHour();
        if (hour == null) {
            throw new IllegalArgumentException("Choisissez un créneau horaire entre 08:00 et 17:00.");
        }
        if (isPast(request.preferredDate(), hour)) {
            throw new IllegalArgumentException("Ce créneau est déjà passé. Choisissez un créneau à venir.");
        }
        boolean taken = occupyingRows(request.preferredDate(), request.preferredDate()).stream()
                .anyMatch(r -> hour.equals(r.getPreferredHour())
                        && !r.getKey().getRequestId().equals(currentRequestId));
        if (taken) {
            throw new IllegalArgumentException("Ce créneau est déjà réservé. Choisissez un autre horaire.");
        }
    }

    @Override
    public List<HarvestSlotDtos.DayAvailability> availability(YearMonth month) {
        LocalDate first = month.atDay(1);
        LocalDate last = month.atEndOfMonth();
        Map<LocalDate, Set<Integer>> taken = new HashMap<>();
        for (HarvestRequestQueue row : occupyingRows(first, last)) {
            taken.computeIfAbsent(row.getPreferredDate(), d -> new HashSet<>()).add(row.getPreferredHour());
        }
        List<HarvestSlotDtos.DayAvailability> days = new ArrayList<>();
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            Set<Integer> busy = taken.getOrDefault(day, Set.of());
            int free = 0;
            for (int h = FIRST_HOUR; h <= LAST_HOUR; h++) {
                if (!busy.contains(h) && !isPast(day, h)) free++;
            }
            days.add(new HarvestSlotDtos.DayAvailability(day, free, SLOTS_PER_DAY, free > 0));
        }
        return days;
    }

    @Override
    public List<HarvestSlotDtos.DaySlot> daySchedule(LocalDate date, UUID viewerId, boolean seeAll) {
        Map<Integer, HarvestRequestQueue> byHour = new HashMap<>();
        for (HarvestRequestQueue row : occupyingRows(date, date)) byHour.putIfAbsent(row.getPreferredHour(), row);
        List<HarvestSlotDtos.DaySlot> slots = new ArrayList<>();
        for (int h = FIRST_HOUR; h <= LAST_HOUR; h++) {
            HarvestRequestQueue row = byHour.get(h);
            String label = String.format("%02d:00-%02d:00", h, h + 1);
            if (row == null) {
                slots.add(new HarvestSlotDtos.DaySlot(h, label, true, isPast(date, h), false, null, null));
            } else {
                boolean mine = viewerId != null && viewerId.equals(row.getFarmerId());
                boolean detailed = mine || seeAll;
                slots.add(new HarvestSlotDtos.DaySlot(h, label, false, isPast(date, h), mine,
                        detailed ? row.getKey().getRequestId() : null,
                        detailed ? row.getOrchardName() : null));
            }
        }
        return slots;
    }

    private Orchard getOrchard(UUID farmerId, UUID orchardId) {
        return orchardRepository.findById(new OrchardKey(farmerId, orchardId))
                .orElseThrow(() -> new ResourceNotFoundException("Verger introuvable."));
    }

    private HarvestRequest getOwned(UUID farmerId, UUID requestId) {
        return harvestRequestRepository.findById(new HarvestRequestKey(farmerId, requestId))
                .orElseThrow(() -> new ResourceNotFoundException("Demande de récolte introuvable."));
    }

    public HarvestRequest getByRequestId(UUID requestId) {
        UUID farmerId = lookupRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de récolte introuvable."))
                .getFarmerId();
        return getOwned(farmerId, requestId);
    }

    /** Toute écriture de demande passe ici : table principale, file du responsable et détection des transitions. */
    public HarvestRequest saveAndIndex(HarvestRequest entity) {
        HarvestRequest before = tracker.isTracking() && entity.getKey() != null
                ? harvestRequestRepository.findById(entity.getKey()).orElse(null) : null;
        HarvestRequest saved = harvestRequestRepository.save(entity);
        queueRepository.save(queueEntity(saved));
        tracker.requestSaved(before, saved);
        return saved;
    }

    public HarvestRequestResponse response(HarvestRequest entity) {
        return toResponse(entity);
    }

    private void ensureEditable(HarvestRequest entity) {
        if ((entity.getStatus() != HarvestRequestStatus.PENDING
                && entity.getStatus() != HarvestRequestStatus.APPROVED
                && entity.getStatus() != HarvestRequestStatus.SCHEDULED)
                || entity.getTourStatus() == TourStatus.IN_PROGRESS
                || entity.getTourStatus() == TourStatus.COMPLETED
                || entity.getTourStatus() == TourStatus.CANCELLED) {
            throw new HarvestRequestNotEditableException(
                    "Modification/annulation impossible : la tournée a déjà démarré ou la demande est clôturée.");
        }
    }

    /** Retire l'étape correspondante de la tournée planifiée et resynchronise les 3 tables de tournées. */
    private void detachFromTour(HarvestRequest request) {
        if (request.getTourId() == null) return;
        Tour tour = tourRepository.findById(request.getTourId()).orElse(null);
        if (tour == null || tour.getStatus() != TourStatus.PLANNED) return;
        UUID requestId = request.getKey().getId();
        List<TourStop> remaining = new ArrayList<>();
        int order = 1;
        for (TourStop stop : tour.getStops() == null ? List.<TourStop>of() : tour.getStops()) {
            if (!requestId.equals(stop.getRequestId())) {
                stop.setStopOrder(order++);
                remaining.add(stop);
            }
        }
        tour.setStops(remaining);
        tour.setUpdatedAt(Instant.now());
        tourProjectionWriter.save(tour, null);
    }

    private HarvestRequestQueue queueEntity(HarvestRequest entity) {
        HarvestRequestQueue row = new HarvestRequestQueue();
        row.setKey(new HarvestRequestQueueKey("ALL", entity.getCreatedAt(), entity.getKey().getId()));
        row.setFarmerId(entity.getKey().getFarmerId());
        row.setOrchardId(entity.getOrchardId());
        row.setRequestType(entity.getRequestType());
        row.setStatus(entity.getStatus());
        row.setPreferredDate(entity.getPreferredDate());
        row.setPreferredHour(entity.getPreferredHour());
        row.setEstimatedQuantityKg(entity.getEstimatedQuantityKg());
        row.setNotes(entity.getNotes());
        row.setUrgencyReason(entity.getUrgencyReason());
        row.setUpdatedAt(entity.getUpdatedAt());
        row.setTourId(entity.getTourId());
        row.setScheduledDate(entity.getScheduledDate());
        row.setTourStatus(entity.getTourStatus());
        row.setRejectionReason(entity.getRejectionReason());
        row.setFarmerName(entity.getFarmerName());
        row.setOrchardName(entity.getOrchardName());
        row.setOliveVarietyName(entity.getOliveVarietyName());
        row.setLatitude(entity.getLatitude());
        row.setLongitude(entity.getLongitude());
        return row;
    }

    private HarvestRequestResponse queueResponse(HarvestRequestQueue row) {
        String orchard = row.getOrchardName() != null ? row.getOrchardName()
                : orchardName(row.getFarmerId(), row.getOrchardId());
        String farmer = row.getFarmerName() != null ? row.getFarmerName()
                : farmerName(row.getFarmerId(), DEFAULT_FARMER_NAME);
        return new HarvestRequestResponse(row.getKey().getRequestId(), row.getOrchardId(), orchard,
                row.getRequestType(), row.getStatus(), row.getPreferredDate(), row.getEstimatedQuantityKg(),
                row.getNotes(), row.getUrgencyReason(), row.getKey().getCreatedAt(), row.getUpdatedAt(), row.getTourId(),
                row.getScheduledDate(), row.getTourStatus(), row.getRejectionReason(), row.getFarmerId(), farmer,
                row.getPreferredHour(), receiptValidated(row.getTourId(), row.getStatus(), row.getTourStatus()));
    }

    /**
     * Le pressoir a-t-il validé la réception de la tournée ? La réception n'existe qu'après la livraison :
     * on ne la lit donc que pour une collecte terminée.
     */
    private boolean receiptValidated(UUID tourId, HarvestRequestStatus status, TourStatus tourStatus) {
        if (tourId == null || (status != HarvestRequestStatus.COMPLETED && tourStatus != TourStatus.COMPLETED)) {
            return false;
        }
        try {
            return receiptByTourRepository.findByTour(tourId).stream().anyMatch(ReceiptByTour::deliveryValidated);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** Lignes antérieures à la dénormalisation : repli sur une lecture du verger. */
    /**
     * Prévient le chef d'équipe d'une tournée encore planifiée qu'une de ses demandes a changé.
     * {@code messageFormat} reçoit la date de la tournée à la place de {@code {date}}.
     */
    private void notifyTeamLeader(UUID tourId, String title, String messageFormat, String type) {
        if (tourId == null) return;
        Tour tour;
        try {
            tour = tourRepository.findById(tourId).orElse(null);
        } catch (RuntimeException ex) {
            return;
        }
        if (tour == null || tour.getTeamLeaderId() == null || tour.getStatus() != TourStatus.PLANNED) return;
        String day = tour.getScheduledDate() == null ? "" : java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")
                .format(tour.getScheduledDate().atZone(oliveconnectBE.config.ResourceTime.ZONE));
        notificationService.notifyUser(tour.getTeamLeaderId(), title, messageFormat.replace("{date}", day), type, tourId);
    }

    private static String farmerLabel(HarvestRequest entity) {
        return entity.getFarmerName() != null ? entity.getFarmerName() : "L'agriculteur";
    }

    private String orchardName(HarvestRequest entity) {
        return entity.getOrchardName() != null ? entity.getOrchardName()
                : orchardName(entity.getKey().getFarmerId(), entity.getOrchardId());
    }

    private String orchardName(UUID farmerId, UUID orchardId) {
        return orchardRepository.findById(new OrchardKey(farmerId, orchardId))
                .map(Orchard::getName)
                .orElse(DELETED_ORCHARD_NAME);
    }

    private String farmerName(UUID farmerId, String fallback) {
        return userRepository.findById(farmerId).map(User::getFullName).orElse(fallback);
    }

    private HarvestRequestResponse toResponse(HarvestRequest entity) {
        String farmer = entity.getFarmerName() != null ? entity.getFarmerName()
                : farmerName(entity.getKey().getFarmerId(), DEFAULT_FARMER_NAME);
        return new HarvestRequestResponse(
                entity.getKey().getId(),
                entity.getOrchardId(),
                orchardName(entity),
                entity.getRequestType(),
                entity.getStatus(),
                entity.getPreferredDate(),
                entity.getEstimatedQuantityKg(),
                entity.getNotes(),
                entity.getUrgencyReason(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getTourId(),
                entity.getScheduledDate(),
                entity.getTourStatus(),
                entity.getRejectionReason(),
                entity.getKey().getFarmerId(),
                farmer,
                entity.getPreferredHour(),
                receiptValidated(entity.getTourId(), entity.getStatus(), entity.getTourStatus()));
    }
}
