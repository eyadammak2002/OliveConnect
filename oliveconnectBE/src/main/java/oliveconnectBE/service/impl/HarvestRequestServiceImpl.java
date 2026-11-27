package oliveconnectBE.service.impl;

import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.dao.HarvestRequestLookupRepository;
import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.HarvestRequestTourLinkRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dao.TourByTeamLeaderRepository;
import oliveconnectBE.dao.TourRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.HarvestRequestSubmission;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestKey;
import oliveconnectBE.entities.HarvestRequestLookup;
import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.HarvestRequestQueueKey;
import oliveconnectBE.entities.HarvestRequestTourLink;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.TourByTeamLeader;
import oliveconnectBE.entities.TourByTeamLeaderKey;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.exception.HarvestRequestNotEditableException;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class HarvestRequestServiceImpl implements HarvestRequestService {

    private final HarvestRequestRepository harvestRequestRepository;
    private final HarvestRequestLookupRepository lookupRepository;
    private final HarvestRequestQueueRepository queueRepository;
    private final HarvestRequestTourLinkRepository tourLinkRepository;
    private final OrchardRepository orchardRepository;
    private final UserRepository userRepository;
    private final TourRepository tourRepository;
    private final TourAllRepository tourAllRepository;
    private final TourByTeamLeaderRepository tourByTeamLeaderRepository;
    private final NotificationService notificationService;

    public HarvestRequestServiceImpl(HarvestRequestRepository harvestRequestRepository,
                                     HarvestRequestLookupRepository lookupRepository,
                                     HarvestRequestQueueRepository queueRepository,
                                     HarvestRequestTourLinkRepository tourLinkRepository,
                                     OrchardRepository orchardRepository,
                                     UserRepository userRepository,
                                     TourRepository tourRepository,
                                     TourAllRepository tourAllRepository,
                                     TourByTeamLeaderRepository tourByTeamLeaderRepository,
                                     NotificationService notificationService) {
        this.harvestRequestRepository = harvestRequestRepository;
        this.lookupRepository = lookupRepository;
        this.queueRepository = queueRepository;
        this.tourLinkRepository = tourLinkRepository;
        this.orchardRepository = orchardRepository;
        this.userRepository = userRepository;
        this.tourRepository = tourRepository;
        this.tourAllRepository = tourAllRepository;
        this.tourByTeamLeaderRepository = tourByTeamLeaderRepository;
        this.notificationService = notificationService;
    }

    @Override
    public List<HarvestRequestResponse> findMine(UUID farmerId) {
        return harvestRequestRepository.findByFarmerId(farmerId).stream()
                .sorted(Comparator.comparing(HarvestRequest::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .map(request -> toResponse(request, orchardName(farmerId, request.getOrchardId())))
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
        return response(entity);
    }

    @Override
    public HarvestRequestResponse create(UUID farmerId, HarvestRequestSubmission request) {
        validateUrgencyReason(request);
        validateOrchard(farmerId, request.orchardId());
        validatePreferredDate(request);
        Instant now = Instant.now();
        HarvestRequest entity = new HarvestRequest();
        entity.setKey(new HarvestRequestKey(farmerId, UUID.randomUUID()));
        apply(entity, request);
        entity.setStatus(HarvestRequestStatus.PENDING);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity = saveAndIndex(entity);
        lookupRepository.save(new HarvestRequestLookup(entity.getKey().getId(), farmerId));
        String name = orchardName(farmerId, entity.getOrchardId());
        String farmerName = userRepository.findById(farmerId).map(user -> user.getFullName()).orElse("Un agriculteur");
        boolean urgent = entity.getRequestType() == HarvestRequestType.URGENT;
        String title = urgent ? "Demande de récolte URGENTE" : "Nouvelle demande de récolte";
        String message = urgent
                ? farmerName + " demande une récolte urgente pour le verger « " + name + " ». Motif : "
                    + entity.getUrgencyReason()
                : "Une demande de récolte a été créée pour « " + name + " » par " + farmerName + ".";
        notificationService.notifyRole(Role.COLLECTION_MANAGER, title, message,
            "HARVEST_REQUEST_CREATED", entity.getKey().getId());
        return toResponse(entity, name);
    }

    @Override
    public HarvestRequestResponse update(UUID farmerId, UUID requestId, HarvestRequestSubmission request) {
        validateUrgencyReason(request);
        HarvestRequest entity = getOwned(farmerId, requestId);
        ensureEditable(entity);
        validateOrchard(farmerId, request.orchardId());
        validatePreferredDate(request);
        apply(entity, request);
        entity.setUpdatedAt(Instant.now());
        entity = saveAndIndex(entity);
        String name = orchardName(farmerId, entity.getOrchardId());
        notificationService.notifyRole(Role.COLLECTION_MANAGER, "Demande de récolte modifiée",
            "Une demande de récolte a été modifiée pour « " + name + " ».",
            "HARVEST_REQUEST_UPDATED", entity.getKey().getId());
        return toResponse(entity, name);
    }

    @Override
    public HarvestRequestResponse cancel(UUID farmerId, UUID requestId) {
        HarvestRequest entity = getOwned(farmerId, requestId);
        ensureEditable(entity);
        detachFromTour(entity);
        entity.setTourId(null);
        entity.setScheduledDate(null);
        entity.setTourStatus(null);
        entity.setStatus(HarvestRequestStatus.CANCELLED);
        entity.setUpdatedAt(Instant.now());
        entity = saveAndIndex(entity);
        String name = orchardName(farmerId, entity.getOrchardId());
        notificationService.notifyRole(Role.COLLECTION_MANAGER, "Demande de récolte annulée",
            "Une demande de récolte a été annulée pour « " + name + " ».",
            "HARVEST_REQUEST_CANCELLED", entity.getKey().getId());
        return toResponse(entity, name);
    }

    private void apply(HarvestRequest entity, HarvestRequestSubmission request) {
        entity.setOrchardId(request.orchardId());
        entity.setRequestType(request.requestType());
        entity.setPreferredDate(request.preferredDate());
        entity.setEstimatedQuantityKg(request.estimatedQuantityKg());
        entity.setNotes(request.notes() == null ? null : request.notes().trim());
        entity.setUrgencyReason(request.requestType() == HarvestRequestType.URGENT
                ? request.urgencyReason().trim() : null);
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

    private void validateOrchard(UUID farmerId, UUID orchardId) {
        orchardRepository.findById(new OrchardKey(farmerId, orchardId))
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

    public HarvestRequest saveAndIndex(HarvestRequest entity) {
        HarvestRequest saved = harvestRequestRepository.save(entity);
        queueRepository.save(queueEntity(saved));
        return saved;
    }

    public HarvestRequestResponse response(HarvestRequest entity) {
        return toResponse(entity, orchardName(entity.getKey().getFarmerId(), entity.getOrchardId()));
    }

    private void ensureEditable(HarvestRequest entity) {
        if ((entity.getStatus() != HarvestRequestStatus.PENDING
                && entity.getStatus() != HarvestRequestStatus.APPROVED
                && entity.getStatus() != HarvestRequestStatus.SCHEDULED)
                || entity.getTourStatus() == oliveconnectBE.entities.enums.TourStatus.IN_PROGRESS
                || entity.getTourStatus() == oliveconnectBE.entities.enums.TourStatus.COMPLETED
                || entity.getTourStatus() == oliveconnectBE.entities.enums.TourStatus.CANCELLED) {
            throw new HarvestRequestNotEditableException(
                    "Modification/annulation impossible : la tournée a déjà démarré ou la demande est clôturée.");
        }
    }

    private void detachFromTour(HarvestRequest request) {
        if (request.getTourId() == null) return;
        Tour tour = tourRepository.findById(request.getTourId()).orElse(null);
        if (tour == null || tour.getStatus() != oliveconnectBE.entities.enums.TourStatus.PLANNED) return;
        tour.setHarvestRequestIds(tour.getHarvestRequestIds().stream()
                .filter(id -> !id.equals(request.getKey().getId())).toList());
        tour.setUpdatedAt(Instant.now());
        tourRepository.save(tour);

        TourAll all = new TourAll();
        all.setKey(new TourAllKey("ALL", tour.getScheduledDate(), tour.getId()));
        all.setStatus(tour.getStatus());
        all.setTeamLeaderId(tour.getTeamLeaderId());
        all.setCreatedByManagerId(tour.getCreatedByManagerId());
        all.setHarvestRequestIds(tour.getHarvestRequestIds());
        all.setTractorId(tour.getTractorId());
        all.setBenneIds(tour.getBenneIds());
        all.setWorkerIds(tour.getWorkerIds());
        all.setResourcesSummary(tour.getResourcesSummary());
        all.setHarvestedQuantityKg(tour.getHarvestedQuantityKg());
        all.setNotes(tour.getNotes());
        all.setCreatedAt(tour.getCreatedAt());
        all.setUpdatedAt(tour.getUpdatedAt());
        tourAllRepository.save(all);

        TourByTeamLeader byLeader = new TourByTeamLeader();
        byLeader.setKey(new TourByTeamLeaderKey(tour.getTeamLeaderId(), tour.getScheduledDate(), tour.getId()));
        byLeader.setStatus(tour.getStatus());
        byLeader.setCreatedByManagerId(tour.getCreatedByManagerId());
        byLeader.setHarvestRequestIds(tour.getHarvestRequestIds());
        byLeader.setTractorId(tour.getTractorId());
        byLeader.setBenneIds(tour.getBenneIds());
        byLeader.setWorkerIds(tour.getWorkerIds());
        byLeader.setResourcesSummary(tour.getResourcesSummary());
        byLeader.setHarvestedQuantityKg(tour.getHarvestedQuantityKg());
        byLeader.setNotes(tour.getNotes());
        byLeader.setCreatedAt(tour.getCreatedAt());
        byLeader.setUpdatedAt(tour.getUpdatedAt());
        tourByTeamLeaderRepository.save(byLeader);
        tourLinkRepository.deleteById(request.getKey().getId());
    }

    private HarvestRequestQueue queueEntity(HarvestRequest entity) {
        HarvestRequestQueue row = new HarvestRequestQueue();
        row.setKey(new HarvestRequestQueueKey("ALL", entity.getCreatedAt(), entity.getKey().getId()));
        row.setFarmerId(entity.getKey().getFarmerId());
        row.setOrchardId(entity.getOrchardId());
        row.setRequestType(entity.getRequestType());
        row.setStatus(entity.getStatus());
        row.setPreferredDate(entity.getPreferredDate());
        row.setEstimatedQuantityKg(entity.getEstimatedQuantityKg());
        row.setNotes(entity.getNotes());
        row.setUrgencyReason(entity.getUrgencyReason());
        row.setUpdatedAt(entity.getUpdatedAt());
        row.setTourId(entity.getTourId());
        row.setScheduledDate(entity.getScheduledDate());
        row.setTourStatus(entity.getTourStatus());
        row.setRejectionReason(entity.getRejectionReason());
        return row;
    }

    private HarvestRequestResponse queueResponse(HarvestRequestQueue row) {
        String orchard = orchardName(row.getFarmerId(), row.getOrchardId());
        return new HarvestRequestResponse(row.getKey().getRequestId(), row.getOrchardId(), orchard,
                row.getRequestType(), row.getStatus(), row.getPreferredDate(), row.getEstimatedQuantityKg(),
                row.getNotes(), row.getUrgencyReason(), row.getKey().getCreatedAt(), row.getUpdatedAt(), row.getTourId(),
                row.getScheduledDate(), row.getTourStatus(), row.getRejectionReason(), row.getFarmerId(),
                userRepository.findById(row.getFarmerId()).map(user -> user.getFullName()).orElse("Agriculteur"));
    }

    private String orchardName(UUID farmerId, UUID orchardId) {
        return orchardRepository.findById(new OrchardKey(farmerId, orchardId))
                .map(Orchard::getName)
                .orElse("Verger supprimé");
    }

    private HarvestRequestResponse toResponse(HarvestRequest entity, String orchardName) {
        return new HarvestRequestResponse(
                entity.getKey().getId(),
                entity.getOrchardId(),
                orchardName,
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
                userRepository.findById(entity.getKey().getFarmerId()).map(user -> user.getFullName()).orElse("Agriculteur"));
    }
}
