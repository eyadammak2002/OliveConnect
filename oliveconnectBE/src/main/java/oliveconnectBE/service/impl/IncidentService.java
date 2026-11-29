package oliveconnectBE.service.impl;

import oliveconnectBE.dao.IncidentRepository;
import oliveconnectBE.dao.TourRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.IncidentDtos.AssigneeResponse;
import oliveconnectBE.dto.IncidentDtos.IncidentReportRequest;
import oliveconnectBE.dto.IncidentDtos.IncidentResponse;
import oliveconnectBE.dto.IncidentDtos.IncidentUpdateRequest;
import oliveconnectBE.entities.Incident;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.IncidentPriority;
import oliveconnectBE.entities.enums.IncidentStatus;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.events.BusinessEventTracker;
import oliveconnectBE.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Cycle de vie des incidents terrain : signalement (chef d'équipe) puis suivi (responsable de collecte). */
@Service
public class IncidentService {

    private static final Set<String> ASSIGNABLE_ROLES = Set.of(
            Role.COLLECTION_MANAGER.name(), Role.LOGISTICS_MANAGER.name(), Role.TEAM_LEADER.name());

    private final IncidentRepository repository;
    private final UserRepository users;
    private final BusinessEventTracker tracker;
    private final TourRepository tours;

    public IncidentService(IncidentRepository repository, UserRepository users, BusinessEventTracker tracker,
                           TourRepository tours) {
        this.repository = repository;
        this.users = users;
        this.tracker = tracker;
        this.tours = tours;
    }

    /** Signalement par le responsable du pressoir sur une livraison (tournée en route ou arrivée). */
    public IncidentResponse reportOnDelivery(IncidentReportRequest request, UUID reporterId) {
        Tour tour = tours.findById(request.tourId())
                .orElseThrow(() -> new ResourceNotFoundException("Livraison (tournée) introuvable."));
        String reporterName = users.findById(reporterId).map(User::getFullName).orElse("Responsable pressoir");
        Incident incident = report(tour, reporterId, reporterName, null, null, null, request.type(),
                request.priority(), request.description());
        return IncidentResponse.of(incident);
    }

    public Incident report(Tour tour, UUID reportedBy, String reporterName, UUID requestId, String orchardName,
                           UUID farmerId, String type, String priority, String description) {
        Instant now = Instant.now();
        Incident incident = new Incident();
        incident.setKey(new Incident.Key(Incident.SCOPE, now, UUID.randomUUID()));
        incident.setTourId(tour.getId());
        incident.setTourDate(tour.getScheduledDate());
        incident.setRequestId(requestId);
        incident.setOrchardName(orchardName);
        incident.setFarmerId(farmerId);
        incident.setReportedBy(reportedBy);
        incident.setReportedByName(reporterName);
        incident.setType(type.trim());
        incident.setPriority(parsePriority(priority));
        incident.setStatus(IncidentStatus.OPEN);
        incident.setDescription(description.trim());
        incident.setUpdatedAt(now);
        Incident saved = repository.save(incident);
        tracker.incidentSaved(null, saved);
        return saved;
    }

    public List<IncidentResponse> findAll() {
        return repository.findByScope(Incident.SCOPE).stream()
                .sorted(Comparator.comparing((Incident i) -> i.getKey().getCreatedAt()).reversed())
                .map(IncidentResponse::of)
                .toList();
    }

    public List<IncidentResponse> findByTour(UUID tourId) {
        return findAll().stream().filter(i -> tourId.equals(i.tourId())).toList();
    }

    public IncidentResponse update(UUID id, IncidentUpdateRequest request) {
        return update(id, request, Role.COLLECTION_MANAGER.name());
    }

    /**
     * Le responsable de collecte peut tout modifier ; le responsable du pressoir ne change que le statut
     * et la note (prise en charge, résolution, clôture des incidents de livraison).
     */
    public IncidentResponse update(UUID id, IncidentUpdateRequest request, String actorRole) {
        if (Role.MILL_MANAGER.name().equals(actorRole) && (request.priority() != null || request.assigneeId() != null)) {
            throw new IllegalArgumentException("Le responsable du pressoir peut modifier le statut et la note uniquement.");
        }
        Incident incident = repository.findByScope(Incident.SCOPE).stream()
                .filter(i -> id.equals(i.id()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Incident introuvable."));
        Incident before = incident.copy();
        if (request.status() != null) incident.setStatus(request.status());
        if (request.priority() != null) incident.setPriority(request.priority());
        if (request.assigneeId() != null && !request.assigneeId().equals(incident.getAssigneeId())) {
            User assignee = users.findById(request.assigneeId())
                    .filter(User::isEnabled)
                    .filter(u -> ASSIGNABLE_ROLES.contains(u.getRole()))
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Responsable invalide : choisissez un responsable de collecte, logistique ou un chef d'équipe."));
            incident.setAssigneeId(assignee.getId());
            incident.setAssigneeName(assignee.getFullName());
            // Assigner un incident ouvert vaut prise en charge.
            if (incident.getStatus() == IncidentStatus.OPEN && request.status() == null) {
                incident.setStatus(IncidentStatus.IN_PROGRESS);
            }
        }
        if (request.resolutionNote() != null) {
            incident.setResolutionNote(request.resolutionNote().isBlank() ? null : request.resolutionNote().trim());
        }
        incident.setUpdatedAt(Instant.now());
        Incident saved = repository.save(incident);
        tracker.incidentSaved(before, saved);
        return IncidentResponse.of(saved);
    }

    public List<AssigneeResponse> assignees() {
        return users.findAll().stream()
                .filter(User::isEnabled)
                .filter(u -> ASSIGNABLE_ROLES.contains(u.getRole()))
                .map(u -> new AssigneeResponse(u.getId(), u.getFullName(), u.getRole()))
                .sorted(Comparator.comparing(AssigneeResponse::fullName, Comparator.nullsLast(String::compareTo)))
                .toList();
    }

    private static IncidentPriority parsePriority(String priority) {
        try {
            return priority == null ? IncidentPriority.MEDIUM : IncidentPriority.valueOf(priority);
        } catch (IllegalArgumentException ex) {
            return IncidentPriority.MEDIUM;
        }
    }
}
