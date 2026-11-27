package oliveconnectBE.service.impl;

import oliveconnectBE.dao.HarvestRequestTourLinkRepository;
import oliveconnectBE.dao.BenneRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dao.TourByTeamLeaderRepository;
import oliveconnectBE.dao.TourRepository;
import oliveconnectBE.dao.TractorRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dao.WorkerRepository;
import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.TeamLeaderResponse;
import oliveconnectBE.dto.TourCompletionRequest;
import oliveconnectBE.dto.TourCreateRequest;
import oliveconnectBE.dto.TourResponse;
import oliveconnectBE.dto.TourUpdateRequest;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestTourLink;
import oliveconnectBE.entities.Benne;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.TourByTeamLeader;
import oliveconnectBE.entities.TourByTeamLeaderKey;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.Tractor;
import oliveconnectBE.entities.Worker;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import oliveconnectBE.service.interfaces.TourService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class TourServiceImpl implements TourService {

    private final TourRepository tourRepository;
    private final TourAllRepository tourAllRepository;
    private final TourByTeamLeaderRepository teamLeaderRepository;
    private final HarvestRequestTourLinkRepository linkRepository;
    private final UserRepository userRepository;
    private final TractorRepository tractorRepository;
    private final BenneRepository benneRepository;
    private final WorkerRepository workerRepository;
    private final HarvestRequestService harvestRequestService;

    public TourServiceImpl(TourRepository tourRepository, TourAllRepository tourAllRepository,
                           TourByTeamLeaderRepository teamLeaderRepository,
                           HarvestRequestTourLinkRepository linkRepository, UserRepository userRepository,
                           TractorRepository tractorRepository, BenneRepository benneRepository,
                           WorkerRepository workerRepository,
                           HarvestRequestService harvestRequestService) {
        this.tourRepository = tourRepository;
        this.tourAllRepository = tourAllRepository;
        this.teamLeaderRepository = teamLeaderRepository;
        this.linkRepository = linkRepository;
        this.userRepository = userRepository;
        this.tractorRepository = tractorRepository;
        this.benneRepository = benneRepository;
        this.workerRepository = workerRepository;
        this.harvestRequestService = harvestRequestService;
    }

    @Override
    public TourResponse create(UUID managerId, TourCreateRequest request) {
        validateTeamLeader(request.teamLeaderId());
        validateDate(request.scheduledDate());
        List<HarvestRequest> requests = validateSelectableRequests(request.harvestRequestIds());
        validateResources(request.tractorId(), request.benneIds(), request.workerIds());
        Instant now = Instant.now();
        Tour tour = new Tour();
        tour.setId(UUID.randomUUID());
        tour.setScheduledDate(request.scheduledDate());
        tour.setStatus(TourStatus.PLANNED);
        tour.setTeamLeaderId(request.teamLeaderId());
        tour.setCreatedByManagerId(managerId);
        tour.setHarvestRequestIds(requests.stream().map(row -> row.getKey().getId()).toList());
        tour.setTractorId(request.tractorId());
        tour.setBenneIds(normalizeIds(request.benneIds()));
        tour.setWorkerIds(normalizeIds(request.workerIds()));
        tour.setResourcesSummary(clean(request.resourcesSummary()));
        tour.setNotes(clean(request.notes()));
        tour.setCreatedAt(now);
        tour.setUpdatedAt(now);
        tourRepository.save(tour);
        for (HarvestRequest row : requests) {
            row.setStatus(HarvestRequestStatus.SCHEDULED);
            row.setTourId(tour.getId());
            row.setScheduledDate(tour.getScheduledDate());
            row.setTourStatus(TourStatus.PLANNED);
            row.setUpdatedAt(now);
            harvestRequestService.saveAndIndex(row);
            linkRepository.save(new HarvestRequestTourLink(row.getKey().getId(), row.getKey().getFarmerId(), tour.getId()));
        }
        saveProjections(tour);
        return response(tour);
    }

    @Override
    public TourResponse update(UUID tourId, TourUpdateRequest request) {
        Tour tour = getTour(tourId);
        ensurePlanned(tour);
        validateTeamLeader(request.teamLeaderId());
        validateDate(request.scheduledDate());
        List<HarvestRequest> nextRequests = validateSelectableRequests(request.harvestRequestIds(), tourId);
        validateResources(request.tractorId(), request.benneIds(), request.workerIds());
        List<HarvestRequest> previousRequests = loadRequests(tour.getHarvestRequestIds());
        deleteProjections(tour, false);
        Instant now = Instant.now();
        Set<UUID> nextIds = new HashSet<>(request.harvestRequestIds());
        for (HarvestRequest old : previousRequests) {
            if (!nextIds.contains(old.getKey().getId())) {
                clearSchedule(old, now);
                linkRepository.deleteById(old.getKey().getId());
            }
        }
        tour.setScheduledDate(request.scheduledDate());
        tour.setTeamLeaderId(request.teamLeaderId());
        tour.setHarvestRequestIds(nextRequests.stream().map(row -> row.getKey().getId()).toList());
        tour.setTractorId(request.tractorId());
        tour.setBenneIds(normalizeIds(request.benneIds()));
        tour.setWorkerIds(normalizeIds(request.workerIds()));
        tour.setResourcesSummary(clean(request.resourcesSummary()));
        tour.setNotes(clean(request.notes()));
        tour.setUpdatedAt(now);
        tourRepository.save(tour);
        for (HarvestRequest row : nextRequests) {
            row.setStatus(HarvestRequestStatus.SCHEDULED);
            row.setTourId(tourId);
            row.setScheduledDate(tour.getScheduledDate());
            row.setTourStatus(TourStatus.PLANNED);
            row.setUpdatedAt(now);
            harvestRequestService.saveAndIndex(row);
            linkRepository.save(new HarvestRequestTourLink(row.getKey().getId(), row.getKey().getFarmerId(), tourId));
        }
        saveProjections(tour);
        return response(tour);
    }

    @Override
    public void cancel(UUID tourId) {
        Tour tour = getTour(tourId);
        ensurePlanned(tour);
        Instant now = Instant.now();
        for (HarvestRequest row : loadRequests(tour.getHarvestRequestIds())) {
            clearSchedule(row, now);
            linkRepository.deleteById(row.getKey().getId());
        }
        tour.setStatus(TourStatus.CANCELLED);
        tour.setUpdatedAt(now);
        tourRepository.save(tour);
        deleteProjections(tour, false);
        saveProjections(tour);
    }

    @Override
    public List<TourResponse> findAll() {
        return tourAllRepository.findByScope("ALL").stream()
                .map(row -> tourRepository.findById(row.getKey().getTourId()).orElse(null))
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing(Tour::getScheduledDate))
                .map(this::response)
                .toList();
    }

    @Override
    public List<TourResponse> findMine(UUID teamLeaderId) {
        return teamLeaderRepository.findByTeamLeaderId(teamLeaderId).stream()
                .map(row -> tourRepository.findById(row.getKey().getTourId()).orElse(null))
                .filter(java.util.Objects::nonNull)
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
        tourRepository.save(tour);
        for (HarvestRequest row : loadRequests(tour.getHarvestRequestIds())) {
            row.setTourStatus(TourStatus.IN_PROGRESS);
            row.setUpdatedAt(now);
            harvestRequestService.saveAndIndex(row);
        }
        saveProjections(tour);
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
        tour.setHarvestedQuantityKg(request.harvestedQuantityKg());
        if (request.notes() != null && !request.notes().isBlank()) {
            tour.setNotes(request.notes().trim());
        }
        tour.setUpdatedAt(now);
        tourRepository.save(tour);
        for (HarvestRequest row : loadRequests(tour.getHarvestRequestIds())) {
            row.setStatus(HarvestRequestStatus.COMPLETED);
            row.setTourStatus(TourStatus.COMPLETED);
            row.setUpdatedAt(now);
            harvestRequestService.saveAndIndex(row);
        }
        saveProjections(tour);
        return response(tour);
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
        return tourRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tournée introuvable."));
    }

    private List<HarvestRequest> validateSelectableRequests(List<UUID> ids) {
        return validateSelectableRequests(ids, null);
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

    private List<HarvestRequest> loadRequests(List<UUID> ids) {
        List<HarvestRequest> rows = new ArrayList<>();
        for (UUID id : ids) rows.add(harvestRequestService.getByRequestId(id));
        return rows;
    }

    private void validateTeamLeader(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Chef d'équipe introuvable."));
        if (!user.isEnabled() || !Role.TEAM_LEADER.name().equals(user.getRole())) {
            throw new IllegalArgumentException("L'utilisateur sélectionné n'est pas un chef d'équipe actif.");
        }
    }

    private void validateDate(Instant date) {
        if (date.isBefore(Instant.now())) throw new IllegalArgumentException("La date de tournée doit être future.");
    }

    private void validateResources(UUID tractorId, List<UUID> benneIds, List<UUID> workerIds) {
        if (tractorId != null) {
            Tractor tractor = tractorRepository.findById(tractorId)
                    .orElseThrow(() -> new ResourceNotFoundException("Tracteur introuvable."));
            if (!tractor.isAvailable()) throw new IllegalArgumentException("Le tracteur sélectionné est indisponible.");
        }
        for (UUID id : normalizeIds(benneIds)) {
            Benne benne = benneRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Benne introuvable : " + id));
            if (!Boolean.TRUE.equals(benne.getAvailable())) {
                throw new IllegalArgumentException("Une benne sélectionnée est indisponible.");
            }
        }
        for (UUID id : normalizeIds(workerIds)) {
            Worker worker = workerRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Ouvrier introuvable : " + id));
            if (!worker.isAvailable()) throw new IllegalArgumentException("Un ouvrier sélectionné est indisponible.");
        }
    }

    private List<UUID> normalizeIds(List<UUID> ids) { return ids == null ? List.of() : List.copyOf(ids); }

    private void clearSchedule(HarvestRequest row, Instant now) {
        row.setStatus(HarvestRequestStatus.APPROVED);
        row.setTourId(null);
        row.setScheduledDate(null);
        row.setTourStatus(null);
        row.setUpdatedAt(now);
        harvestRequestService.saveAndIndex(row);
    }

    private void ensurePlanned(Tour tour) {
        if (tour.getStatus() != TourStatus.PLANNED) {
            throw new IllegalArgumentException("Cette opération est possible uniquement avant le démarrage de la tournée.");
        }
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private void saveProjections(Tour tour) {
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
        teamLeaderRepository.save(byLeader);
    }

    private void deleteProjections(Tour tour, boolean keepLeader) {
        tourAllRepository.deleteById(new TourAllKey("ALL", tour.getScheduledDate(), tour.getId()));
        if (!keepLeader) {
            teamLeaderRepository.deleteById(new TourByTeamLeaderKey(tour.getTeamLeaderId(), tour.getScheduledDate(), tour.getId()));
        }
    }

    private TourResponse response(Tour tour) {
        String leader = userRepository.findById(tour.getTeamLeaderId()).map(User::getFullName).orElse("Chef d'équipe");
        List<HarvestRequestResponse> requests = loadRequests(tour.getHarvestRequestIds()).stream()
                .map(harvestRequestService::response)
                .toList();
        return new TourResponse(tour.getId(), tour.getScheduledDate(), tour.getStatus(), tour.getTeamLeaderId(),
            leader, tour.getCreatedByManagerId(), tour.getHarvestRequestIds(), requests,
            tour.getTractorId(), tour.getBenneIds(), tour.getWorkerIds(),
                tour.getResourcesSummary(), tour.getHarvestedQuantityKg(), tour.getNotes(),
                tour.getCreatedAt(), tour.getUpdatedAt());
    }
}