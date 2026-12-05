package oliveconnectBE.service.impl;

import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dao.TourByTeamLeaderRepository;
import oliveconnectBE.dao.TourRepository;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.TourByTeamLeader;
import oliveconnectBE.entities.TourByTeamLeaderKey;
import oliveconnectBE.events.BusinessEventTracker;
import oliveconnectBE.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

/**
 * Écrit une tournée dans ses trois tables (tours, tours_all, tours_by_team_leader).
 * Toute création/modification de tournée ou d'étape doit passer par ici pour garder
 * les projections dénormalisées synchronisées.
 */
@Component
public class TourProjectionWriter {

    public static final String ALL_SCOPE = "ALL";

    private final TourRepository tourRepository;
    private final TourAllRepository tourAllRepository;
    private final TourByTeamLeaderRepository teamLeaderRepository;
    private final BusinessEventTracker tracker;

    public TourProjectionWriter(TourRepository tourRepository, TourAllRepository tourAllRepository,
                                TourByTeamLeaderRepository teamLeaderRepository, BusinessEventTracker tracker) {
        this.tourRepository = tourRepository;
        this.tourAllRepository = tourAllRepository;
        this.teamLeaderRepository = teamLeaderRepository;
        this.tracker = tracker;
    }

    /**
     * Enregistre la tournée et ses projections. {@code previous} est l'état avant modification
     * (ou {@code null}) : si la date ou le chef d'équipe changent, la clé des projections change
     * et l'ancienne ligne doit être supprimée.
     */
    @CacheEvict(cacheNames = CacheConfig.ADMIN_STATS, allEntries = true)
    public Tour save(Tour tour, Tour previous) {
        // État avant écriture, relu en base : sert à détecter les transitions (statut, étapes, quantités…).
        Tour before = tracker.isTracking() && tour.getId() != null
                ? tourRepository.findById(tour.getId()).orElse(null) : null;
        if (previous != null) {
            deleteProjections(previous);
        }
        Tour saved = tourRepository.save(tour);
        tourAllRepository.save(toAll(saved));
        teamLeaderRepository.save(toTeamLeader(saved));
        tracker.tourSaved(before, saved);
        return saved;
    }

    @CacheEvict(cacheNames = CacheConfig.ADMIN_STATS, allEntries = true)
    public void deleteProjections(Tour tour) {
        tourAllRepository.deleteById(new TourAllKey(ALL_SCOPE, tour.getScheduledDate(), tour.getId()));
        teamLeaderRepository.deleteById(
                new TourByTeamLeaderKey(tour.getTeamLeaderId(), tour.getScheduledDate(), tour.getId()));
    }

    /** Copie superficielle utilisée pour mémoriser les clés avant modification. */
    public static Tour keySnapshot(Tour tour) {
        Tour copy = new Tour();
        copy.setId(tour.getId());
        copy.setScheduledDate(tour.getScheduledDate());
        copy.setTeamLeaderId(tour.getTeamLeaderId());
        return copy;
    }

    public static Tour fromAll(TourAll row) {
        Tour tour = new Tour();
        tour.setId(row.getKey().getTourId());
        tour.setScheduledDate(row.getKey().getScheduledDate());
        tour.setStatus(row.getStatus());
        tour.setTeamLeaderId(row.getTeamLeaderId());
        tour.setTeamLeaderName(row.getTeamLeaderName());
        tour.setCreatedByManagerId(row.getCreatedByManagerId());
        tour.setStops(row.getStops() == null ? new ArrayList<>() : row.getStops());
        tour.setAssignedResources(row.getAssignedResources() == null ? new ArrayList<>() : row.getAssignedResources());
        tour.setPressoirId(row.getPressoirId());
        tour.setPressoirName(row.getPressoirName());
        tour.setResourcesSummary(row.getResourcesSummary());
        tour.setHarvestedQuantityKg(row.getHarvestedQuantityKg());
        tour.setNotes(row.getNotes());
        tour.setCreatedAt(row.getCreatedAt());
        tour.setUpdatedAt(row.getUpdatedAt());
        return tour;
    }

    public static Tour fromTeamLeader(TourByTeamLeader row) {
        Tour tour = new Tour();
        tour.setId(row.getKey().getTourId());
        tour.setScheduledDate(row.getKey().getScheduledDate());
        tour.setStatus(row.getStatus());
        tour.setTeamLeaderId(row.getKey().getTeamLeaderId());
        tour.setTeamLeaderName(row.getTeamLeaderName());
        tour.setCreatedByManagerId(row.getCreatedByManagerId());
        tour.setStops(row.getStops() == null ? new ArrayList<>() : row.getStops());
        tour.setAssignedResources(row.getAssignedResources() == null ? new ArrayList<>() : row.getAssignedResources());
        tour.setPressoirId(row.getPressoirId());
        tour.setPressoirName(row.getPressoirName());
        tour.setResourcesSummary(row.getResourcesSummary());
        tour.setHarvestedQuantityKg(row.getHarvestedQuantityKg());
        tour.setNotes(row.getNotes());
        tour.setCreatedAt(row.getCreatedAt());
        tour.setUpdatedAt(row.getUpdatedAt());
        return tour;
    }

    private TourAll toAll(Tour tour) {
        TourAll all = new TourAll();
        all.setKey(new TourAllKey(ALL_SCOPE, tour.getScheduledDate(), tour.getId()));
        all.setStatus(tour.getStatus());
        all.setTeamLeaderId(tour.getTeamLeaderId());
        all.setTeamLeaderName(tour.getTeamLeaderName());
        all.setCreatedByManagerId(tour.getCreatedByManagerId());
        all.setStops(tour.getStops());
        all.setAssignedResources(tour.getAssignedResources());
        all.setPressoirId(tour.getPressoirId());
        all.setPressoirName(tour.getPressoirName());
        all.setResourcesSummary(tour.getResourcesSummary());
        all.setHarvestedQuantityKg(tour.getHarvestedQuantityKg());
        all.setNotes(tour.getNotes());
        all.setCreatedAt(tour.getCreatedAt());
        all.setUpdatedAt(tour.getUpdatedAt());
        return all;
    }

    private TourByTeamLeader toTeamLeader(Tour tour) {
        TourByTeamLeader byLeader = new TourByTeamLeader();
        byLeader.setKey(new TourByTeamLeaderKey(tour.getTeamLeaderId(), tour.getScheduledDate(), tour.getId()));
        byLeader.setStatus(tour.getStatus());
        byLeader.setTeamLeaderName(tour.getTeamLeaderName());
        byLeader.setCreatedByManagerId(tour.getCreatedByManagerId());
        byLeader.setStops(tour.getStops());
        byLeader.setAssignedResources(tour.getAssignedResources());
        byLeader.setPressoirId(tour.getPressoirId());
        byLeader.setPressoirName(tour.getPressoirName());
        byLeader.setResourcesSummary(tour.getResourcesSummary());
        byLeader.setHarvestedQuantityKg(tour.getHarvestedQuantityKg());
        byLeader.setNotes(tour.getNotes());
        byLeader.setCreatedAt(tour.getCreatedAt());
        byLeader.setUpdatedAt(tour.getUpdatedAt());
        return byLeader;
    }
}
