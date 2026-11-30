package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionDistributionDTO;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionKpiDTO;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionOperationDTO;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionPeriodDTO;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionPointDTO;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionShareDTO;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionSupervisionResponse;
import oliveconnectBE.dto.CollectionSupervisionDtos.VehicleDTO;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.entities.BusinessEventByEntity;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.events.BusinessEventStore;
import oliveconnectBE.service.impl.HarvestMonitoringServiceImpl.TourHarvest;
import oliveconnectBE.service.interfaces.CollectionSupervisionService;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/**
 * Supervision des collectes : tournées de la projection tours_all (lues par plage sur scheduled_date),
 * vergers (coordonnées et région de repli) et historique métier (horodatage du démarrage et de la clôture
 * des tournées, pour la durée moyenne).
 */
@Service
public class CollectionSupervisionServiceImpl implements CollectionSupervisionService {

    static final int MAX_DAYS = 366;
    /** Collectes planifiées à venir affichées sur la carte et comptées dans « planifiées ». */
    static final int UPCOMING_DAYS = 14;
    static final int RECENT_OPERATIONS_LIMIT = 20;
    /** Nombre maximal de tournées terminées dont on lit l'historique pour mesurer la durée. */
    static final int MAX_DURATION_SAMPLES = 200;
    private static final int TIMELINE_LIMIT = 200;

    private final TourAllRepository tourAllRepository;
    private final OrchardRepository orchardRepository;
    private final BusinessEventStore eventStore;

    public CollectionSupervisionServiceImpl(TourAllRepository tourAllRepository, OrchardRepository orchardRepository,
                                            BusinessEventStore eventStore) {
        this.tourAllRepository = tourAllRepository;
        this.orchardRepository = orchardRepository;
        this.eventStore = eventStore;
    }

    @Override
    public CollectionSupervisionResponse supervision(int days) {
        return supervision(days, LocalDate.now(ResourceTime.ZONE));
    }

    CollectionSupervisionResponse supervision(int days, LocalDate today) {
        if (days < 1 || days > MAX_DAYS) {
            throw new IllegalArgumentException("La période doit être comprise entre 1 et " + MAX_DAYS + " jours.");
        }
        LocalDate start = today.minusDays(days - 1L);
        LocalDate upcomingTo = today.plusDays(UPCOMING_DAYS);

        // Période analysée + collectes planifiées à venir, puis période précédente de même durée.
        List<TourHarvest> loaded = load(start, upcomingTo);
        List<TourHarvest> history = loaded.stream().filter(t -> !localDay(t.tour()).isAfter(today)).toList();
        List<TourHarvest> previous = load(start.minusDays(days), start.minusDays(1));
        Map<UUID, Orchard> orchards = new HashMap<>();
        orchardRepository.findAll().forEach(orchard -> orchards.put(orchard.getKey().getId(), orchard));

        double collectedKg = round(history.stream().mapToDouble(TourHarvest::kg).sum());
        long previousCompleted = count(previous, TourStatus.COMPLETED);
        double previousKg = round(previous.stream().mapToDouble(TourHarvest::kg).sum());
        List<Long> durations = durations(history);
        Double averageMinutes = durations.isEmpty() ? null
                : round(durations.stream().mapToLong(Long::longValue).average().orElse(0) / 60.0);

        CollectionKpiDTO summary = new CollectionKpiDTO(
                count(loaded, TourStatus.IN_PROGRESS),
                count(history, TourStatus.COMPLETED),
                count(loaded, TourStatus.PLANNED),
                collectedKg,
                averageMinutes,
                durations.size(),
                previousCompleted > 0 ? previousCompleted : null,
                previousKg > 0 ? previousKg : null);

        Granularity step = days <= 31 ? Granularity.DAY : Granularity.WEEK;
        return new CollectionSupervisionResponse(start, today, upcomingTo, step, summary,
                points(loaded, orchards), distribution(history, loaded, orchards, collectedKg),
                evolution(history, HarvestMonitoringServiceImpl.buckets(start, today, step)),
                recentOperations(loaded));
    }

    /* ---------- Chargement ---------- */

    private List<TourHarvest> load(LocalDate first, LocalDate last) {
        Instant from = first.atStartOfDay(ResourceTime.ZONE).toInstant();
        Instant toExclusive = last.plusDays(1).atStartOfDay(ResourceTime.ZONE).toInstant();
        return tourAllRepository.findByScopeBetween(TourProjectionWriter.ALL_SCOPE, from, toExclusive).stream()
                .map(TourProjectionWriter::fromAll)
                .filter(tour -> tour.getStatus() != null && tour.getStatus() != TourStatus.CANCELLED)
                .map(HarvestMonitoringServiceImpl::harvestOf)
                .toList();
    }

    /* ---------- Durée des collectes ---------- */

    /**
     * Durées (secondes) des tournées terminées : de l'événement TOUR_STARTED le plus récent à la clôture
     * (TOUR_COMPLETED). Les tournées sans l'un des deux horodatages sont ignorées.
     */
    private List<Long> durations(List<TourHarvest> history) {
        return history.stream()
                .map(TourHarvest::tour)
                .filter(tour -> tour.getStatus() == TourStatus.COMPLETED)
                .sorted(Comparator.comparing(Tour::getScheduledDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(MAX_DURATION_SAMPLES)
                .map(this::durationSeconds)
                .filter(Objects::nonNull)
                .toList();
    }

    private Long durationSeconds(Tour tour) {
        Instant started = null;
        Instant completed = null;
        for (BusinessEventByEntity event : eventStore.timeline(tour.getId(), TIMELINE_LIMIT)) {
            if (!tour.getId().equals(event.getEntityId()) || event.getKey() == null) continue;
            Instant at = event.getKey().getCreatedAt();
            if ("TOUR_STARTED".equals(event.getEventType()) && (started == null || at.isAfter(started))) started = at;
            if ("TOUR_COMPLETED".equals(event.getEventType()) && (completed == null || at.isAfter(completed))) completed = at;
        }
        if (started == null || completed == null || !completed.isAfter(started)) return null;
        return Duration.between(started, completed).getSeconds();
    }

    /* ---------- Carte ---------- */

    private List<CollectionPointDTO> points(List<TourHarvest> tours, Map<UUID, Orchard> orchards) {
        List<CollectionPointDTO> points = new ArrayList<>();
        for (TourHarvest harvest : tours) {
            Tour tour = harvest.tour();
            List<VehicleDTO> vehicles = vehicles(tour);
            for (TourStop stop : stops(tour)) {
                Orchard orchard = stop.getOrchardId() != null ? orchards.get(stop.getOrchardId()) : null;
                // Coordonnées copiées dans l'étape, sinon celles du verger.
                boolean stopLocated = stop.getLatitude() != null && stop.getLongitude() != null;
                Double lat = stopLocated ? stop.getLatitude() : orchard != null ? orchard.getLatitude() : null;
                Double lng = stopLocated ? stop.getLongitude() : orchard != null ? orchard.getLongitude() : null;
                points.add(new CollectionPointDTO(tour.getId(), stop.getRequestId(), stop.getOrchardId(),
                        firstNonNull(stop.getOrchardName(), orchard, Orchard::getName),
                        firstNonNull(stop.getFarmerName(), orchard, Orchard::getFarmerName),
                        orchard != null ? blankToNull(orchard.getGovernorate()) : null,
                        lat, lng, stopStatus(tour, stop), tour.getScheduledDate(), tour.getTeamLeaderName(),
                        tour.getPressoirName(), stop.getEstimatedQuantity(),
                        harvest.allocated() ? stop.getHarvestedQuantity() : null, vehicles));
            }
        }
        points.sort(Comparator.comparing(CollectionPointDTO::scheduledDate, Comparator.nullsLast(Comparator.reverseOrder())));
        return points;
    }

    /** Tracteurs et bennes affectés à la tournée (copie figée des ressources). */
    private static List<VehicleDTO> vehicles(Tour tour) {
        if (tour.getAssignedResources() == null) return List.of();
        return tour.getAssignedResources().stream()
                .filter(Objects::nonNull)
                .filter(r -> r.getCategory() == ResourceCategory.TRACTOR || r.getCategory() == ResourceCategory.BENNE)
                .filter(r -> r.getNameOrMatricule() != null && !r.getNameOrMatricule().isBlank())
                .map(r -> new VehicleDTO(r.getCategory().name(), r.getNameOrMatricule()))
                .toList();
    }

    /** Statut d'un lieu : terminé si la tournée ou l'étape est terminée, sinon celui de la tournée. */
    static TourStatus stopStatus(Tour tour, TourStop stop) {
        if (tour.getStatus() == TourStatus.COMPLETED || stop.getStatus() == HarvestRequestStatus.COMPLETED) {
            return TourStatus.COMPLETED;
        }
        return tour.getStatus() == TourStatus.IN_PROGRESS ? TourStatus.IN_PROGRESS : TourStatus.PLANNED;
    }

    /* ---------- Répartition ---------- */

    private CollectionDistributionDTO distribution(List<TourHarvest> history, List<TourHarvest> loaded,
                                                   Map<UUID, Orchard> orchards, double totalKg) {
        Map<String, double[]> byOrchard = new LinkedHashMap<>();
        Map<String, String> orchardLabels = new HashMap<>();
        Map<String, double[]> byRegion = new LinkedHashMap<>();
        double unallocated = 0;
        for (TourHarvest harvest : history) {
            if (!harvest.allocated()) {
                unallocated += harvest.kg();
                continue;
            }
            for (TourStop stop : stops(harvest.tour())) {
                Double kg = stop.getHarvestedQuantity();
                if (kg == null || kg <= 0) continue;
                Orchard orchard = stop.getOrchardId() != null ? orchards.get(stop.getOrchardId()) : null;
                String orchardKey = stop.getOrchardId() != null ? stop.getOrchardId().toString()
                        : "name:" + Objects.toString(stop.getOrchardName(), "").trim().toLowerCase();
                byOrchard.computeIfAbsent(orchardKey, k -> new double[1])[0] += kg;
                orchardLabels.putIfAbsent(orchardKey, firstNonNull(stop.getOrchardName(), orchard, Orchard::getName));
                String region = orchard != null ? blankToNull(orchard.getGovernorate()) : null;
                byRegion.computeIfAbsent(region == null ? "" : region.trim(), k -> new double[1])[0] += kg;
            }
        }

        List<CollectionShareDTO> orchardShares = shares(byOrchard, orchardLabels::get, totalKg);
        List<CollectionShareDTO> regionShares = shares(byRegion, key -> key.isEmpty() ? null : key, totalKg);

        long completed = count(history, TourStatus.COMPLETED);
        long inProgress = count(loaded, TourStatus.IN_PROGRESS);
        long planned = count(loaded, TourStatus.PLANNED);
        long tours = completed + inProgress + planned;
        List<CollectionShareDTO> statusShares = tours == 0 ? List.of() : List.of(
                new CollectionShareDTO(TourStatus.COMPLETED.name(), "Terminées", completed, percent(completed, tours)),
                new CollectionShareDTO(TourStatus.IN_PROGRESS.name(), "En cours", inProgress, percent(inProgress, tours)),
                new CollectionShareDTO(TourStatus.PLANNED.name(), "Planifiées", planned, percent(planned, tours)));

        return new CollectionDistributionDTO(totalKg, round(unallocated), orchardShares, regionShares, statusShares);
    }

    private static List<CollectionShareDTO> shares(Map<String, double[]> values, Function<String, String> label, double total) {
        if (total <= 0) return List.of();
        return values.entrySet().stream()
                .filter(entry -> entry.getValue()[0] > 0)
                .map(entry -> new CollectionShareDTO(entry.getKey(), label.apply(entry.getKey()),
                        round(entry.getValue()[0]), percent(entry.getValue()[0], total)))
                .sorted(Comparator.comparingDouble(CollectionShareDTO::value).reversed())
                .toList();
    }

    /* ---------- Évolution ---------- */

    private List<CollectionPeriodDTO> evolution(List<TourHarvest> history, List<LocalDate[]> buckets) {
        List<CollectionPeriodDTO> periods = new ArrayList<>();
        for (LocalDate[] bucket : buckets) {
            double kg = 0;
            long completed = 0;
            for (TourHarvest harvest : history) {
                LocalDate day = localDay(harvest.tour());
                if (day.isBefore(bucket[0]) || !day.isBefore(bucket[1])) continue;
                kg += harvest.kg();
                if (harvest.status() == TourStatus.COMPLETED) completed++;
            }
            periods.add(new CollectionPeriodDTO(bucket[0], bucket[1], round(kg), completed));
        }
        return periods;
    }

    /* ---------- Dernières opérations ---------- */

    private List<CollectionOperationDTO> recentOperations(List<TourHarvest> tours) {
        return tours.stream()
                .sorted(Comparator.comparing(CollectionSupervisionServiceImpl::occurredAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(RECENT_OPERATIONS_LIMIT)
                .map(harvest -> {
                    Tour tour = harvest.tour();
                    List<String> names = stops(tour).stream().map(TourStop::getOrchardName)
                            .filter(Objects::nonNull).distinct().toList();
                    return new CollectionOperationDTO(tour.getId(), tour.getStatus(), names, tour.getTeamLeaderName(),
                            tour.getPressoirName(), tour.getScheduledDate(), occurredAt(harvest),
                            harvest.kg() > 0 ? harvest.kg() : null);
                })
                .toList();
    }

    private static Instant occurredAt(TourHarvest harvest) {
        Tour tour = harvest.tour();
        if (tour.getUpdatedAt() != null) return tour.getUpdatedAt();
        if (tour.getCreatedAt() != null) return tour.getCreatedAt();
        return tour.getScheduledDate();
    }

    /* ---------- Utilitaires ---------- */

    private static LocalDate localDay(Tour tour) {
        return tour.getScheduledDate().atZone(ResourceTime.ZONE).toLocalDate();
    }

    private static List<TourStop> stops(Tour tour) {
        return tour.getStops() == null ? List.of() : tour.getStops();
    }

    private static String firstNonNull(String value, Orchard orchard, Function<Orchard, String> fallback) {
        if (value != null && !value.isBlank()) return value;
        return orchard != null ? blankToNull(fallback.apply(orchard)) : null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static long count(List<TourHarvest> tours, TourStatus status) {
        return tours.stream().filter(t -> t.status() == status).count();
    }

    private static double percent(double value, double total) {
        return total > 0 ? Math.round(value / total * 1000) / 10.0 : 0;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
