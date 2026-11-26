package oliveconnectBE.service.impl;

import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.HarvestRequestSubmission;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestKey;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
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
    private final OrchardRepository orchardRepository;
    private final NotificationService notificationService;

    public HarvestRequestServiceImpl(HarvestRequestRepository harvestRequestRepository,
                                     OrchardRepository orchardRepository,
                                     NotificationService notificationService) {
        this.harvestRequestRepository = harvestRequestRepository;
        this.orchardRepository = orchardRepository;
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
    public HarvestRequestResponse create(UUID farmerId, HarvestRequestSubmission request) {
        validateOrchard(farmerId, request.orchardId());
        validatePreferredDate(request);
        Instant now = Instant.now();
        HarvestRequest entity = new HarvestRequest();
        entity.setKey(new HarvestRequestKey(farmerId, UUID.randomUUID()));
        apply(entity, request);
        entity.setStatus(HarvestRequestStatus.PENDING);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity = harvestRequestRepository.save(entity);
        String name = orchardName(farmerId, entity.getOrchardId());
        notificationService.notifyRole(Role.COLLECTION_MANAGER, "Nouvelle demande de récolte",
            "Une demande de récolte a été créée pour « " + name + " ».",
            "HARVEST_REQUEST_CREATED", entity.getKey().getId());
        return toResponse(entity, name);
    }

    @Override
    public HarvestRequestResponse update(UUID farmerId, UUID requestId, HarvestRequestSubmission request) {
        HarvestRequest entity = getOwned(farmerId, requestId);
        ensureEditable(entity);
        validateOrchard(farmerId, request.orchardId());
        validatePreferredDate(request);
        apply(entity, request);
        entity.setUpdatedAt(Instant.now());
        entity = harvestRequestRepository.save(entity);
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
        entity.setStatus(HarvestRequestStatus.CANCELLED);
        entity.setUpdatedAt(Instant.now());
        entity = harvestRequestRepository.save(entity);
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

    private void ensureEditable(HarvestRequest entity) {
        if (entity.getStatus() != HarvestRequestStatus.PENDING) {
            throw new HarvestRequestNotEditableException();
        }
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
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
