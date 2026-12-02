package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dao.TourByTeamLeaderRepository;
import oliveconnectBE.dao.TourRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.TeamLeaderResponse;
import oliveconnectBE.dto.FieldIncidentRequest;
import oliveconnectBE.dto.StopHarvestRequest;
import oliveconnectBE.dto.TourCompletionRequest;
import oliveconnectBE.dto.TourCreateRequest;
import oliveconnectBE.dto.TourResponse;
import oliveconnectBE.dto.TourUpdateRequest;
import oliveconnectBE.dto.TourPlanningDtos.PressoirCapacityDTO;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.events.NotificationDetails;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import oliveconnectBE.service.interfaces.TourService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class TourServiceImpl implements TourService {

    private final TourRepository tourRepository;
    private final TourAllRepository tourAllRepository;
    private final TourByTeamLeaderRepository teamLeaderRepository;
    private final TourProjectionWriter projectionWriter;
    private final UserRepository userRepository;
    private final ResourceStore resources;
    private final HarvestRequestService harvestRequestService;
    private final TourPlanningServiceImpl planning;
    private final NotificationService notifications;
    private final IncidentService incidents;

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH);

    public TourServiceImpl(TourRepository tourRepository, TourAllRepository tourAllRepository,
                           TourByTeamLeaderRepository teamLeaderRepository,
                           TourProjectionWriter projectionWriter, UserRepository userRepository,
                           ResourceStore resources, HarvestRequestService harvestRequestService,
                           TourPlanningServiceImpl planning, NotificationService notifications,
                           IncidentService incidents) {
        this.tourRepository = tourRepository;
        this.tourAllRepository = tourAllRepository;
        this.teamLeaderRepository = teamLeaderRepository;
        this.projectionWriter = projectionWriter;
        this.userRepository = userRepository;
        this.resources = resources;
        this.harvestRequestService = harvestRequestService;
        this.planning = planning;
        this.notifications = notifications;
        this.incidents = incidents;
    }

    /**
     * Crée une tournée après les contrôles bloquants (date non saturée, ressources libres ce jour-là,
     * capacité des bennes et du pressoir, acquittement de l'alerte pluie), puis l'écrit dans
     * tours / tours_all / tours_by_team_leader et notifie agriculteurs et chef d'équipe.
     */
    @Override
    public TourResponse create(UUID managerId, TourCreateRequest request) {
        validateDate(request.scheduledDate());
        Plan plan = validatePlan(request.scheduledDate(), request.harvestRequestIds(), null, request.teamLeaderId(),
                request.pressoirId(), request.tractorIds(), request.benneIds(), request.workerIds(),
                request.equipmentIds(), request.rainWarningAcknowledged());
        Instant now = Instant.now();
        Tour tour = new Tour();
        tour.setId(UUID.randomUUID());
        tour.setScheduledDate(request.scheduledDate());
        tour.setStatus(TourStatus.PLANNED);
        tour.setCreatedByManagerId(managerId);
        tour.setCreatedAt(now);
        applyPlan(tour, plan, request.resourcesSummary(), request.notes(), now);
        projectionWriter.save(tour, null);
        notifyPlanned(tour, plan);
        return response(tour);
    }

    @Override
    public TourResponse update(UUID tourId, TourUpdateRequest request) {
        Tour tour = getTour(tourId);
        ensurePlanned(tour);
        validateDate(request.scheduledDate());
        Plan plan = validatePlan(request.scheduledDate(), request.harvestRequestIds(), tourId, request.teamLeaderId(),
                request.pressoirId(), request.tractorIds(), request.benneIds(), request.workerIds(),
                request.equipmentIds(), request.rainWarningAcknowledged());
        Tour previousKeys = TourProjectionWriter.keySnapshot(tour);
        Instant now = Instant.now();
        Set<UUID> nextIds = new HashSet<>(request.harvestRequestIds());
        List<HarvestRequest> removed = new ArrayList<>();
        for (HarvestRequest old : loadRequests(requestIds(tour))) {
            if (!nextIds.contains(old.getKey().getId())) {
                clearSchedule(old, now);
                removed.add(old);
            }
        }
        tour.setScheduledDate(request.scheduledDate());
        applyPlan(tour, plan, request.resourcesSummary(), request.notes(), now);
        projectionWriter.save(tour, previousKeys);
        notifyUpdated(tour, previousKeys, plan.requests(), removed);
        return response(tour);
    }

    @Override
    public void cancel(UUID tourId) {
        Tour tour = getTour(tourId);
        ensurePlanned(tour);
        Instant now = Instant.now();
        List<HarvestRequest> rows = loadRequests(requestIds(tour));
        for (HarvestRequest row : rows) {
            clearSchedule(row, now);
        }
        tour.getStops().forEach(stop -> stop.setStatus(HarvestRequestStatus.APPROVED));
        tour.setStatus(TourStatus.CANCELLED);
        tour.setUpdatedAt(now);
        projectionWriter.save(tour, null);

        String message = "La tournée prévue le " + day(tour) + " a été annulée.";
        // Notification BACKWARD : la tournée planifiée revient en arrière, chaque acteur reprend sa part.
        NotificationDetails cancelled = NotificationDetails.transition(TourStatus.PLANNED, TourStatus.CANCELLED);
        rows.stream()
                .map(row -> row.getKey().getFarmerId())
                .filter(Objects::nonNull)
                .distinct()
                .forEach(farmerId -> notifications.notifyUser(farmerId, "Tournée annulée",
                        message + " Votre demande reste validée et pourra être replanifiée.", "TOUR_CANCELLED",
                        tour.getId(), cancelled));
        notifications.notifyUser(tour.getTeamLeaderId(), "Tournée annulée", message, "TOUR_CANCELLED", tour.getId(),
                cancelled);
        // Le pressoir est prévenu par le suivi des changements (TOUR_CANCELLED).
        notifications.notifyRole(Role.LOGISTICS_MANAGER, "Tournée annulée",
                "La tournée prévue le " + day(tour) + pressoirSuffix(tour)
                        + " a été annulée. Les ressources réservées sont libérées.",
                "TOUR_CANCELLED", tour.getId(), cancelled);
    }

    @Override
    public List<TourResponse> findAll() {
        // Lecture d'une seule partition : la projection contient toute la tournée (étapes + ressources).
        return tourAllRepository.findByScope(TourProjectionWriter.ALL_SCOPE).stream()
                .map(TourProjectionWriter::fromAll)
                .sorted(Comparator.comparing(Tour::getScheduledDate))
                .map(this::response)
                .toList();
    }

    @Override
    public List<TourResponse> findMine(UUID teamLeaderId) {
        return teamLeaderRepository.findByTeamLeaderId(teamLeaderId).stream()
                .map(TourProjectionWriter::fromTeamLeader)
                .sorted(Comparator.comparing(Tour::getScheduledDate))
                .map(this::response)
                .toList();
    }

    @Override
    public TourResponse start(UUID teamLeaderId, UUID tourId) {
        Tour tour = getAssignedTour(teamLeaderId, tourId);
        if (tour.getStatus() != TourStatus.PLANNED) {
            throw new IllegalArgumentException("Seule une tournée planifiée peut démarrer.");
        }
        Instant now = Instant.now();
        tour.setStatus(TourStatus.IN_PROGRESS);
        tour.setUpdatedAt(now);
        List<HarvestRequest> rows = loadRequests(requestIds(tour));
        for (HarvestRequest row : rows) {
            row.setTourStatus(TourStatus.IN_PROGRESS);
            row.setUpdatedAt(now);
            harvestRequestService.saveAndIndex(row);
        }
        projectionWriter.save(tour, null);

        String date = day(tour);
        for (HarvestRequest row : rows) {
            notifications.notifyUser(row.getKey().getFarmerId(), "Collecte en cours",
                    "L'équipe de récolte a démarré la tournée du " + date + ". La collecte de votre verger « "
                            + orchardLabel(row) + " » est en cours.",
                    "TOUR_STARTED", tour.getId());
        }
        // Responsable de collecte, administrateur et logistique : notifiés par le suivi des changements (TOUR_STARTED).
        return response(tour);
    }

    @Override
    public TourResponse complete(UUID teamLeaderId, UUID tourId, TourCompletionRequest request) {
        Tour tour = getAssignedTour(teamLeaderId, tourId);
        if (tour.getStatus() != TourStatus.IN_PROGRESS) {
            throw new IllegalArgumentException("Seule une tournée en cours peut être clôturée.");
        }
        Instant now = Instant.now();
        tour.setStatus(TourStatus.COMPLETED);
        // Les saisies par verger du chef d'équipe font foi : le total de clôture en est la somme. Le total saisi
        // n'est retenu que pour une tournée sans aucune saisie par verger.
        tour.setHarvestedQuantityKg(HarvestQuantities.recordedStopsKg(tour)
                .map(kg -> (int) Math.round(kg))
                .orElse(request.harvestedQuantityKg()));
        if (request.notes() != null && !request.notes().isBlank()) {
            tour.setNotes(request.notes().trim());
        }
        tour.setUpdatedAt(now);
        Set<UUID> alreadyNotified = new HashSet<>();
        tour.getStops().stream()
                .filter(stop -> stop.getStatus() == HarvestRequestStatus.COMPLETED)
                .forEach(stop -> alreadyNotified.add(stop.getRequestId()));
        List<HarvestRequest> rows = loadRequests(requestIds(tour));
        for (HarvestRequest row : rows) {
            row.setStatus(HarvestRequestStatus.COMPLETED);
            row.setTourStatus(TourStatus.COMPLETED);
            row.setUpdatedAt(now);
            harvestRequestService.saveAndIndex(row);
        }
        tour.getStops().forEach(stop -> stop.setStatus(HarvestRequestStatus.COMPLETED));
        projectionWriter.save(tour, null);
        notifyHarvested(tour, rows, alreadyNotified);
        return response(tour);
    }

    /**
     * Enregistre la quantité récoltée sur un verger (étape) d'une tournée en cours.
     * La quantité est un cumul : elle remplace la valeur précédente de l'étape.
     */
    @Override
    public TourResponse recordStopHarvest(UUID teamLeaderId, UUID tourId, UUID requestId, StopHarvestRequest request) {
        Tour tour = getAssignedTour(teamLeaderId, tourId);
        if (tour.getStatus() != TourStatus.IN_PROGRESS) {
            throw new IllegalArgumentException("La tournée doit être démarrée pour enregistrer une récolte.");
        }
        TourStop stop = tour.getStops().stream()
                .filter(s -> requestId.equals(s.getRequestId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Ce verger ne fait pas partie de la tournée."));
        boolean wasCompleted = stop.getStatus() == HarvestRequestStatus.COMPLETED;
        stop.setHarvestedQuantity(request.harvestedQuantityKg().doubleValue());
        // Une étape terminée passe à COMPLETED ; sinon elle reste au statut de planification.
        stop.setStatus(request.completed() ? HarvestRequestStatus.COMPLETED : HarvestRequestStatus.SCHEDULED);
        tour.setUpdatedAt(Instant.now());
        projectionWriter.save(tour, null);
        if (request.completed() && !wasCompleted) {
            notifyFarmerOfStop(tour, stop.getRequestId(), "Récolte de votre verger terminée",
                    "La récolte de votre verger « " + Objects.requireNonNullElse(stop.getOrchardName(), "")
                            + " » est terminée : "
                            + String.format(Locale.FRENCH, "%,.0f kg récoltés", stop.getHarvestedQuantity())
                            + ". Les olives partent vers le pressoir"
                            + (tour.getPressoirName() != null ? " " + tour.getPressoirName() : "") + ".",
                    "TOUR_STOP_HARVESTED");
        }
        return response(tour);
    }

    @Override
    public TourResponse completeAtMill(UUID tourId, int receivedKg, String notes) {
        Tour tour = getTour(tourId);
        if (tour.getStatus() != TourStatus.IN_PROGRESS) {
            throw new IllegalArgumentException("Seule une tournée en cours peut être clôturée à la réception.");
        }
        Instant now = Instant.now();
        tour.setStatus(TourStatus.COMPLETED);
        // La réception au pressoir est un événement distinct de la récolte : le poids reçu est enregistré dans la
        // réception, jamais comme quantité récoltée. Seules les saisies par verger du chef d'équipe sont reprises.
        HarvestQuantities.recordedStopsKg(tour).ifPresent(kg -> tour.setHarvestedQuantityKg((int) Math.round(kg)));
        if (notes != null && !notes.isBlank()) tour.setNotes(notes.trim());
        tour.setUpdatedAt(now);
        for (HarvestRequest row : loadRequests(requestIds(tour))) {
            row.setStatus(HarvestRequestStatus.COMPLETED);
            row.setTourStatus(TourStatus.COMPLETED);
            row.setUpdatedAt(now);
            harvestRequestService.saveAndIndex(row);
        }
        tour.getStops().forEach(stop -> stop.setStatus(HarvestRequestStatus.COMPLETED));
        projectionWriter.save(tour, null);
        return response(tour);
    }

    /** Transmet un incident terrain aux responsables de collecte et en garde une trace pour le chef d'équipe. */
    @Override
    public void reportIncident(UUID teamLeaderId, UUID tourId, FieldIncidentRequest request) {
        Tour tour = getAssignedTour(teamLeaderId, tourId);
        if (tour.getStatus() == TourStatus.COMPLETED || tour.getStatus() == TourStatus.CANCELLED) {
            throw new IllegalArgumentException("Impossible de signaler un incident sur une tournée clôturée.");
        }
        String orchard = request.requestId() == null ? null : tour.getStops().stream()
                .filter(s -> request.requestId().equals(s.getRequestId()))
                .map(TourStop::getOrchardName)
                .filter(Objects::nonNull)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Ce verger ne fait pas partie de la tournée."));
        String priority = switch (request.priority()) {
            case "HIGH" -> "haute";
            case "LOW" -> "basse";
            default -> "moyenne";
        };
        String day = DAY_FORMAT.format(tour.getScheduledDate().atZone(ResourceTime.ZONE));
        String title = "Incident terrain : " + request.type().trim();
        String message = "Tournée du " + day + (orchard != null ? " · " + orchard : "")
                + " · priorité " + priority + " — " + request.description().trim();
        UUID farmerId = request.requestId() == null ? null : farmerOf(request.requestId());
        incidents.report(tour, teamLeaderId, tour.getTeamLeaderName(), request.requestId(), orchard, farmerId, request.type(),
                request.priority(), request.description());
        notifications.notifyUser(teamLeaderId, title, message, "FIELD_INCIDENT_SENT", tour.getId());
        if (request.requestId() != null) {
            notifyFarmerOfStop(tour, request.requestId(), "Incident lors de la collecte",
                    "Un incident (" + request.type().trim() + ") a été signalé lors de la collecte de votre verger « "
                            + orchard + " » le " + day
                            + ". Le responsable de collecte est informé et vous tiendra au courant.",
                    "FIELD_INCIDENT_FARMER");
        }
    }

    @Override
    public List<TeamLeaderResponse> findTeamLeaders() {
        return userRepository.findAll().stream()
                .filter(User::isEnabled)
                .filter(user -> Role.TEAM_LEADER.name().equals(user.getRole()))
                .map(user -> new TeamLeaderResponse(user.getId(), user.getFullName()))
                .sorted(Comparator.comparing(TeamLeaderResponse::fullName))
                .toList();
    }

    private Tour getAssignedTour(UUID teamLeaderId, UUID tourId) {
        Tour tour = getTour(tourId);
        if (!teamLeaderId.equals(tour.getTeamLeaderId())) {
            throw new ResourceNotFoundException("Tournée introuvable pour ce chef d'équipe.");
        }
        return tour;
    }

    private Tour getTour(UUID id) {
        Tour tour = tourRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tournée introuvable."));
        if (tour.getStops() == null) tour.setStops(new ArrayList<>());
        if (tour.getAssignedResources() == null) tour.setAssignedResources(new ArrayList<>());
        return tour;
    }

    private List<HarvestRequest> loadRequests(List<UUID> ids) {
        List<HarvestRequest> rows = new ArrayList<>();
        for (UUID id : ids) rows.add(harvestRequestService.getByRequestId(id));
        return rows;
    }

    private User validateTeamLeader(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Chef d'équipe introuvable."));
        if (!user.isEnabled() || !Role.TEAM_LEADER.name().equals(user.getRole())) {
            throw new IllegalArgumentException("L'utilisateur sélectionné n'est pas un chef d'équipe actif.");
        }
        return user;
    }

    private void validateDate(Instant date) {
        if (date.isBefore(Instant.now())) throw new IllegalArgumentException("La date de tournée doit être future.");
    }

    /** Résultat des contrôles : tout ce qu'il faut pour écrire la tournée. */
    private record Plan(LocalDate day, User leader, PressoirCapacityDTO pressoir, List<HarvestRequest> requests,
                        List<ResourceSnapshot> resources, double tonnageKg, int rainProbability) { }

    private Plan validatePlan(Instant scheduledDate, List<UUID> requestIds, UUID currentTourId, UUID teamLeaderId,
                              UUID pressoirId, List<UUID> tractorIds, List<UUID> benneIds, List<UUID> workerIds,
                              List<UUID> equipmentIds, boolean rainWarningAcknowledged) {
        LocalDate day = scheduledDate.atZone(planning.zone()).toLocalDate();
        TourPlanningServiceImpl.DayAvailability availability = planning.availability(day, currentTourId);
        String date = day.format(DAY_FORMAT);

        if (availability.summary().isBlocked()) {
            throw new IllegalArgumentException("Le " + date + " est saturé ou indisponible (bennes libres : "
                    + availability.summary().availableBennesCount() + ", tracteurs libres : "
                    + availability.summary().availableTractorsCount() + ", chefs d'équipe libres : "
                    + availability.summary().availableTeamLeadersCount() + ").");
        }

        User leader = validateTeamLeader(teamLeaderId);
        if (!availability.freeTeamLeaders().containsKey(leader.getId())) {
            throw new IllegalArgumentException(leader.getFullName() + " est déjà affecté(e) à une tournée le " + date + ".");
        }

        List<ResourceSnapshot> snapshots = new ArrayList<>();
        snapshots.addAll(freeResources(availability, ResourceCategory.TRACTOR, tractorIds, "Tracteur", date));
        snapshots.addAll(freeResources(availability, ResourceCategory.BENNE, benneIds, "Benne", date));
        snapshots.addAll(freeResources(availability, ResourceCategory.WORKER, workerIds, "Ouvrier", date));
        snapshots.addAll(freeResources(availability, ResourceCategory.EQUIPMENT, equipmentIds, "Matériel", date));
        if (snapshots.stream().noneMatch(snapshot -> snapshot.getCategory() == ResourceCategory.TRACTOR)) {
            throw new IllegalArgumentException("Sélectionnez au moins un tracteur.");
        }

        List<HarvestRequest> requests = validateSelectableRequests(requestIds, currentTourId);
        double tonnage = requests.stream()
                .map(HarvestRequest::getEstimatedQuantityKg)
                .filter(java.util.Objects::nonNull)
                .mapToDouble(Integer::doubleValue)
                .sum();

        double benneCapacity = normalizeIds(benneIds).stream()
                .mapToDouble(id -> TourPlanningServiceImpl.benneCapacityKg(
                        availability.freeResources().get(ResourceCategory.BENNE).get(id)))
                .sum();
        if (benneCapacity < tonnage) {
            throw new IllegalArgumentException(String.format(Locale.FRENCH,
                    "Capacité des bennes insuffisante : %,.0f kg pour %,.0f kg estimés.", benneCapacity, tonnage));
        }

        PressoirCapacityDTO pressoir = availability.pressoirs().get(pressoirId);
        if (pressoir == null) {
            throw new IllegalArgumentException("Le pressoir sélectionné est introuvable ou indisponible.");
        }
        if (tonnage > pressoir.remainingCapacityKg()) {
            throw new IllegalArgumentException(String.format(Locale.FRENCH,
                    "Capacité du pressoir %s dépassée le %s : %,.0f kg libres pour %,.0f kg estimés.",
                    pressoir.pressoirName(), date, pressoir.remainingCapacityKg(), tonnage));
        }

        int rain = availability.rainProbability();
        if (rain > planning.rainThreshold() && !rainWarningAcknowledged) {
            throw new IllegalArgumentException("Risque de pluie élevé le " + date + " (" + rain
                    + " %) : confirmez la planification malgré l'alerte météo.");
        }
        return new Plan(day, leader, pressoir, requests, snapshots, tonnage, rain);
    }

    private List<ResourceSnapshot> freeResources(TourPlanningServiceImpl.DayAvailability availability,
                                                 ResourceCategory category, List<UUID> ids, String label, String date) {
        List<UUID> normalized = normalizeIds(ids);
        if (new HashSet<>(normalized).size() != normalized.size()) {
            throw new IllegalArgumentException(label + " sélectionné(e) plusieurs fois.");
        }
        Map<UUID, Resource> free = availability.freeResources().getOrDefault(category, Map.of());
        List<ResourceSnapshot> snapshots = new ArrayList<>();
        for (UUID id : normalized) {
            Resource resource = free.get(id);
            if (resource == null) {
                String name = resources.findAll(category, null).stream()
                        .filter(item -> id.equals(item.resourceId()))
                        .map(Resource::getNameOrMatricule)
                        .findFirst()
                        .orElseThrow(() -> new ResourceNotFoundException(label + " introuvable : " + id));
                throw new IllegalArgumentException(label + " « " + name + " » n'est pas disponible le " + date + ".");
            }
            snapshots.add(TourPlanningServiceImpl.snapshot(resource));
        }
        return snapshots;
    }

    private void applyPlan(Tour tour, Plan plan, String resourcesSummary, String notes, Instant now) {
        tour.setTeamLeaderId(plan.leader().getId());
        tour.setTeamLeaderName(plan.leader().getFullName());
        tour.setPressoirId(plan.pressoir().pressoirId());
        tour.setPressoirName(plan.pressoir().pressoirName());
        tour.setAssignedResources(plan.resources());
        tour.setResourcesSummary(clean(resourcesSummary));
        tour.setNotes(clean(notes));
        tour.setUpdatedAt(now);
        for (HarvestRequest row : plan.requests()) {
            schedule(row, tour, now);
        }
        tour.setStops(toStops(plan.requests()));
    }

    private void notifyPlanned(Tour tour, Plan plan) {
        String date = plan.day().format(DAY_FORMAT);
        for (HarvestRequest row : plan.requests()) {
            notifications.notifyUser(row.getKey().getFarmerId(), "Collecte planifiée",
                    "Collecte planifiée le " + date + " pour votre verger " + Objects.requireNonNullElse(row.getOrchardName(), "")
                            + ". Modifiable/annulable avant le démarrage.",
                    "TOUR_PLANNED", row.getKey().getId());
        }
        StringBuilder message = new StringBuilder("Nouvelle tournée le ").append(date).append(" : ")
                .append(plan.requests().size()).append(" verger(s), ")
                .append(String.format(Locale.FRENCH, "%,.0f kg estimés", plan.tonnageKg()))
                .append(", destination ").append(plan.pressoir().pressoirName()).append('.');
        if (plan.rainProbability() > planning.rainThreshold()) {
            message.append(" ⚠ Alerte pluie : ").append(plan.rainProbability())
                    .append(" % de probabilité, prévoyez des bâches.");
        }
        notifications.notifyUser(plan.leader().getId(), "Tournée assignée", message.toString(), "TOUR_ASSIGNED", tour.getId());
        int resourceCount = tour.getAssignedResources() == null ? 0 : tour.getAssignedResources().size();
        notifications.notifyRole(Role.LOGISTICS_MANAGER, "Nouvelle tournée planifiée",
                "Nouvelle tournée planifiée le " + date + " mobilisant " + resourceCount + " ressource(s) "
                        + "(chef d'équipe : " + plan.leader().getFullName() + ").",
                "TOUR_PLANNED_LOGISTICS", tour.getId());
        // Responsable pressoir (livraison attendue), collecte et administrateur : suivi des changements (TOUR_PLANNED).
    }

    /**
     * Modification d'une tournée planifiée : les agriculteurs conservés ou ajoutés et le chef d'équipe sont
     * prévenus ; les agriculteurs retirés reçoivent un message dédié ; l'ancien chef d'équipe est prévenu s'il change.
     */
    private void notifyUpdated(Tour tour, Tour previous, List<HarvestRequest> current, List<HarvestRequest> removed) {
        String message = "La tournée prévue le " + day(tour) + " a été mise à jour par le responsable de collecte.";
        notifyFarmersOnce(current, "Tournée modifiée", message, "TOUR_UPDATED", tour.getId());
        for (HarvestRequest row : removed) {
            notifications.notifyUser(row.getKey().getFarmerId(), "Verger retiré d'une tournée",
                    "Votre verger « " + orchardLabel(row) + " » a été retiré de la tournée du " + day(previous)
                            + ". Votre demande reste validée et pourra être replanifiée.",
                    "TOUR_UPDATED", tour.getId());
        }
        notifications.notifyUser(tour.getTeamLeaderId(), "Tournée modifiée", message, "TOUR_UPDATED", tour.getId());
        notifications.notifyRole(Role.LOGISTICS_MANAGER, "Tournée modifiée",
                "La tournée du " + day(previous) + " a été modifiée : désormais le " + day(tour) + ", "
                        + current.size() + " verger(s)" + pressoirSuffix(tour) + ".",
                "TOUR_UPDATED", tour.getId());
        if (previous.getTeamLeaderId() != null && !previous.getTeamLeaderId().equals(tour.getTeamLeaderId())) {
            notifications.notifyUser(previous.getTeamLeaderId(), "Tournée réassignée",
                    "La tournée du " + day(previous) + " a été confiée à un autre chef d'équipe.",
                    "TOUR_UPDATED", tour.getId());
        }
    }

    /** Clôture terrain par le chef d'équipe : agriculteurs, responsables de collecte et responsables pressoir. */
    private void notifyHarvested(Tour tour, List<HarvestRequest> rows, Set<UUID> alreadyNotified) {
        for (HarvestRequest row : rows) {
            if (alreadyNotified.contains(row.getKey().getId())) continue;
            Double harvested = tour.getStops().stream()
                    .filter(stop -> row.getKey().getId().equals(stop.getRequestId()))
                    .map(TourStop::getHarvestedQuantity)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
            notifications.notifyUser(row.getKey().getFarmerId(), "Récolte terminée",
                    "La récolte de votre verger « " + orchardLabel(row) + " » est terminée"
                            + (harvested != null ? String.format(Locale.FRENCH, " (%,.0f kg récoltés)", harvested) : "") + ".",
                    "TOUR_HARVESTED", tour.getId());
        }
        // Responsable pressoir (livraison prête à réceptionner), collecte, logistique, administrateur et chef d'équipe :
        // suivi des changements (TOUR_COMPLETED, avec bilan).
    }

    /** Une seule notification par agriculteur, même s'il a plusieurs vergers dans la tournée. */
    private void notifyFarmersOnce(List<HarvestRequest> rows, String title, String message, String type, UUID tourId) {
        rows.stream()
                .map(row -> row.getKey().getFarmerId())
                .filter(Objects::nonNull)
                .distinct()
                .forEach(farmerId -> notifications.notifyUser(farmerId, title, message, type, tourId));
    }

    /** Prévient l'agriculteur propriétaire d'une étape (verger) de la tournée. */
    private void notifyFarmerOfStop(Tour tour, UUID requestId, String title, String message, String type) {
        UUID farmerId = farmerOf(requestId);
        if (farmerId != null) notifications.notifyUser(farmerId, title, message, type, tour.getId());
    }

    private UUID farmerOf(UUID requestId) {
        try {
            return harvestRequestService.getByRequestId(requestId).getKey().getFarmerId();
        } catch (RuntimeException ex) {
            return null; // demande introuvable : l'action terrain ne doit pas échouer pour une notification
        }
    }

    private static String pressoirSuffix(Tour tour) {
        return tour.getPressoirName() == null ? "" : ", pressoir " + tour.getPressoirName();
    }

    private static String day(Tour tour) {
        return tour.getScheduledDate() == null ? "" : DAY_FORMAT.format(tour.getScheduledDate().atZone(ResourceTime.ZONE));
    }

    private static String orchardLabel(HarvestRequest row) {
        return Objects.requireNonNullElse(row.getOrchardName(), "");
    }

    private List<HarvestRequest> validateSelectableRequests(List<UUID> ids, UUID currentTourId) {
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new IllegalArgumentException("Une demande ne peut apparaître qu'une fois dans une tournée.");
        }
        List<HarvestRequest> requests = loadRequests(ids);
        for (HarvestRequest row : requests) {
            boolean available = row.getStatus() == HarvestRequestStatus.APPROVED
                    || (row.getStatus() == HarvestRequestStatus.SCHEDULED
                    && currentTourId != null && currentTourId.equals(row.getTourId()));
            if (!available) {
                throw new IllegalArgumentException("Toutes les demandes sélectionnées doivent être approuvées et disponibles.");
            }
        }
        return requests;
    }

    private List<UUID> normalizeIds(List<UUID> ids) { return ids == null ? List.of() : List.copyOf(ids); }

    private void schedule(HarvestRequest row, Tour tour, Instant now) {
        row.setStatus(HarvestRequestStatus.SCHEDULED);
        row.setTourId(tour.getId());
        row.setScheduledDate(tour.getScheduledDate());
        row.setTourStatus(TourStatus.PLANNED);
        row.setUpdatedAt(now);
        harvestRequestService.saveAndIndex(row);
    }

    private void clearSchedule(HarvestRequest row, Instant now) {
        row.setStatus(HarvestRequestStatus.APPROVED);
        row.setTourId(null);
        row.setScheduledDate(null);
        row.setTourStatus(null);
        row.setUpdatedAt(now);
        harvestRequestService.saveAndIndex(row);
    }

    /** Construit les étapes imbriquées à partir des références étendues de la demande. */
    private List<TourStop> toStops(List<HarvestRequest> requests) {
        List<TourStop> stops = new ArrayList<>();
        int order = 1;
        for (HarvestRequest row : requests) {
            stops.add(TourStop.builder()
                    .requestId(row.getKey().getId())
                    .orchardId(row.getOrchardId())
                    .orchardName(row.getOrchardName())
                    .farmerName(row.getFarmerName())
                    .latitude(row.getLatitude())
                    .longitude(row.getLongitude())
                    .estimatedQuantity(row.getEstimatedQuantityKg() == null ? null
                            : row.getEstimatedQuantityKg().doubleValue())
                    .status(HarvestRequestStatus.SCHEDULED)
                    .stopOrder(order++)
                    .build());
        }
        return stops;
    }

    private static List<UUID> requestIds(Tour tour) {
        return tour.getStops() == null ? List.of()
                : tour.getStops().stream().map(TourStop::getRequestId).toList();
    }

    private List<UUID> resourceIds(Tour tour, ResourceCategory category) {
        return tour.getAssignedResources() == null ? List.of()
                : tour.getAssignedResources().stream()
                        .filter(resource -> resource.getCategory() == category)
                        .map(ResourceSnapshot::getResourceId)
                        .toList();
    }

    private void ensurePlanned(Tour tour) {
        if (tour.getStatus() != TourStatus.PLANNED) {
            throw new IllegalArgumentException("Cette opération est possible uniquement avant le démarrage de la tournée.");
        }
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private TourResponse response(Tour tour) {
        String leader = tour.getTeamLeaderName() != null ? tour.getTeamLeaderName()
                : userRepository.findById(tour.getTeamLeaderId()).map(User::getFullName).orElse("Chef d'équipe");
        List<UUID> requestIds = requestIds(tour);
        List<HarvestRequestResponse> requests = loadRequests(requestIds).stream()
                .map(harvestRequestService::response)
                .toList();
        List<UUID> tractors = resourceIds(tour, ResourceCategory.TRACTOR);
        return new TourResponse(tour.getId(), tour.getScheduledDate(), tour.getStatus(), tour.getTeamLeaderId(),
                leader, tour.getCreatedByManagerId(), requestIds, requests,
                tractors.isEmpty() ? null : tractors.get(0), tractors,
                resourceIds(tour, ResourceCategory.BENNE), resourceIds(tour, ResourceCategory.WORKER),
                resourceIds(tour, ResourceCategory.EQUIPMENT), tour.getPressoirId(), tour.getPressoirName(),
                tour.getStops(), tour.getAssignedResources(), tour.getResourcesSummary(), tour.getHarvestedQuantityKg(),
                HarvestQuantities.harvestedKg(tour), tour.getNotes(),
                tour.getCreatedAt(), tour.getUpdatedAt());
    }
}
