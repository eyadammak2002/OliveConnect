package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestDistributionDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestMonitoringResponse;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestOperationDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestPeriodDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestShareDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestSummaryDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.OrchardHarvestProgressDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.OrchardHarvestStopDTO;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.service.interfaces.HarvestMonitoringService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Suivi des récoltes de la coopérative, calculé à partir des tournées (projection tours_all, lue par
 * plage sur la colonne de clustering scheduled_date) et des vergers (surface, nombre total).
 */
@Service
public class HarvestMonitoringServiceImpl implements HarvestMonitoringService {

    /** Plage maximale acceptée (un peu plus de 3 ans). */
    static final long MAX_RANGE_DAYS = 3 * 366 + 1;
    static final int MAX_BUCKETS = 400;
    static final int RECENT_OPERATIONS_LIMIT = 20;

    private final TourAllRepository tourAllRepository;
    private final OrchardRepository orchardRepository;

    public HarvestMonitoringServiceImpl(TourAllRepository tourAllRepository, OrchardRepository orchardRepository) {
        this.tourAllRepository = tourAllRepository;
        this.orchardRepository = orchardRepository;
    }

    @Override
    public HarvestMonitoringResponse monitoring(LocalDate from, LocalDate to, Granularity granularity) {
        LocalDate start = from;
        LocalDate end = to;
        if (start == null && end == null) {
            LocalDate[] season = currentSeason(LocalDate.now(ResourceTime.ZONE));
            start = season[0];
            end = season[1];
        } else if (start == null || end == null) {
            throw new IllegalArgumentException("Indiquez une date de début et une date de fin.");
        }
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("La date de fin doit être postérieure à la date de début.");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException("La période sélectionnée ne peut pas dépasser 3 ans.");
        }
        Granularity step = granularity != null ? granularity : days <= 45 ? Granularity.DAY
                : days <= 200 ? Granularity.WEEK : Granularity.MONTH;
        List<LocalDate[]> buckets = buckets(start, end, step);
        if (buckets.size() > MAX_BUCKETS) {
            throw new IllegalArgumentException("Trop de points pour cette période : choisissez une granularité plus large.");
        }

        List<TourHarvest> tours = load(start, end);
        List<TourHarvest> previousYear = load(start.minusYears(1), end.minusYears(1));
        List<Orchard> orchards = orchardRepository.findAll();

        List<OrchardHarvestProgressDTO> progress = orchardProgress(tours, orchards);
        double totalKg = round(tours.stream().mapToDouble(TourHarvest::kg).sum());
        double unallocatedKg = round(tours.stream().filter(t -> !t.allocated()).mapToDouble(TourHarvest::kg).sum());
        long orchardsWithActivity = tours.stream()
                .filter(t -> t.status() == TourStatus.IN_PROGRESS || t.status() == TourStatus.COMPLETED)
                .flatMap(t -> stops(t.tour()).stream())
                .map(HarvestMonitoringServiceImpl::orchardKey)
                .distinct()
                .count();
        long previousCompleted = previousYear.stream().filter(t -> t.status() == TourStatus.COMPLETED).count();
        double previousKg = round(previousYear.stream().mapToDouble(TourHarvest::kg).sum());

        HarvestSummaryDTO summary = new HarvestSummaryDTO(
                count(tours, TourStatus.IN_PROGRESS),
                count(tours, TourStatus.COMPLETED),
                count(tours, TourStatus.PLANNED),
                totalKg,
                unallocatedKg,
                orchardsWithActivity,
                orchards.size(),
                previousCompleted > 0 ? previousCompleted : null,
                previousKg > 0 ? previousKg : null);

        return new HarvestMonitoringResponse(start, end, step, summary, progress,
                distribution(progress, totalKg, unallocatedKg), evolution(tours, buckets), recentOperations(tours, orchards));
    }

    /** Saison oléicole (même découpage que le tableau de bord) : septembre → février inclus. */
    static LocalDate[] currentSeason(LocalDate today) {
        int year = today.getMonthValue() >= 9 ? today.getYear() : today.getYear() - 1;
        LocalDate start = LocalDate.of(year, 9, 1);
        return new LocalDate[] { start, start.plusMonths(6).minusDays(1) };
    }

    /* ---------- Chargement ---------- */

    /** Quantité récoltée d'une tournée et indication de sa ventilation par verger. */
    record TourHarvest(Tour tour, double kg, boolean allocated) {
        TourStatus status() { return tour.getStatus(); }
    }

    private List<TourHarvest> load(LocalDate start, LocalDate end) {
        Instant from = start.atStartOfDay(ResourceTime.ZONE).toInstant();
        Instant toExclusive = end.plusDays(1).atStartOfDay(ResourceTime.ZONE).toInstant();
        return tourAllRepository.findByScopeBetween(TourProjectionWriter.ALL_SCOPE, from, toExclusive).stream()
                .map(TourProjectionWriter::fromAll)
                .filter(tour -> tour.getStatus() != null && tour.getStatus() != TourStatus.CANCELLED)
                .map(HarvestMonitoringServiceImpl::harvestOf)
                .toList();
    }

    /**
     * Règle de quantité : les saisies par verger du chef d'équipe font foi ; une tournée clôturée sans
     * aucune saisie par verger compte pour son total déclaré, sans être réparti entre ses vergers.
     */
    static TourHarvest harvestOf(Tour tour) {
        List<TourStop> stops = stops(tour);
        boolean recorded = stops.stream().anyMatch(stop -> positive(stop.getHarvestedQuantity()));
        if (recorded) {
            double kg = stops.stream().map(TourStop::getHarvestedQuantity).filter(Objects::nonNull)
                    .mapToDouble(Double::doubleValue).sum();
            return new TourHarvest(tour, round(kg), true);
        }
        Integer declared = tour.getHarvestedQuantityKg();
        if (tour.getStatus() == TourStatus.COMPLETED && declared != null && declared > 0) {
            return new TourHarvest(tour, declared, false);
        }
        return new TourHarvest(tour, 0, true);
    }

    /* ---------- Avancement par verger ---------- */

    private static final class OrchardAccumulator {
        final UUID orchardId;
        String name;
        String farmerName;
        double harvestedKg;
        double targetKg;
        boolean unallocated;
        boolean anyInProgress;
        boolean anyDone;
        boolean allDone = true;
        final List<OrchardHarvestStopDTO> stops = new ArrayList<>();

        OrchardAccumulator(UUID orchardId) { this.orchardId = orchardId; }
    }

    private List<OrchardHarvestProgressDTO> orchardProgress(List<TourHarvest> tours, List<Orchard> orchards) {
        Map<UUID, Orchard> byId = new HashMap<>();
        orchards.forEach(orchard -> byId.put(orchard.getKey().getId(), orchard));

        Map<UUID, OrchardAccumulator> accumulators = new LinkedHashMap<>();
        for (TourHarvest harvest : tours) {
            Tour tour = harvest.tour();
            for (TourStop stop : stops(tour)) {
                OrchardAccumulator acc = accumulators.computeIfAbsent(orchardKey(stop), OrchardAccumulator::new);
                if (acc.name == null) acc.name = stop.getOrchardName();
                if (acc.farmerName == null) acc.farmerName = stop.getFarmerName();
                Double harvested = harvest.allocated() ? stop.getHarvestedQuantity() : null;
                if (harvested != null) acc.harvestedKg += harvested;
                if (positive(stop.getEstimatedQuantity())) acc.targetKg += stop.getEstimatedQuantity();
                if (!harvest.allocated()) acc.unallocated = true;
                boolean done = tour.getStatus() == TourStatus.COMPLETED || stop.getStatus() == HarvestRequestStatus.COMPLETED;
                acc.anyDone |= done;
                acc.allDone &= done;
                acc.anyInProgress |= tour.getStatus() == TourStatus.IN_PROGRESS;
                acc.stops.add(new OrchardHarvestStopDTO(tour.getId(), stop.getRequestId(), tour.getScheduledDate(),
                        tour.getStatus(), stop.getStatus(), tour.getTeamLeaderName(), stop.getEstimatedQuantity(), harvested));
            }
        }

        return accumulators.values().stream()
                .map(acc -> {
                    Orchard orchard = byId.get(acc.orchardId);
                    String name = acc.name != null ? acc.name : orchard != null ? orchard.getName() : null;
                    String farmer = acc.farmerName != null ? acc.farmerName : orchard != null ? orchard.getFarmerName() : null;
                    BigDecimal area = orchard != null ? orchard.getArea() : null;
                    Double target = acc.targetKg > 0 ? round(acc.targetKg) : null;
                    // Pas de pourcentage si aucun objectif, ou si une partie de la récolte n'est pas ventilée.
                    Double percent = target != null && !acc.unallocated
                            ? Math.round(acc.harvestedKg / target * 1000) / 10.0 : null;
                    TourStatus status = acc.anyInProgress ? TourStatus.IN_PROGRESS
                            : acc.allDone ? TourStatus.COMPLETED
                            : acc.anyDone ? TourStatus.IN_PROGRESS : TourStatus.PLANNED;
                    acc.stops.sort(Comparator.comparing(OrchardHarvestStopDTO::scheduledDate,
                            Comparator.nullsLast(Comparator.reverseOrder())));
                    return new OrchardHarvestProgressDTO(acc.orchardId, name, farmer, area, round(acc.harvestedKg),
                            target, percent, status, acc.unallocated, List.copyOf(acc.stops));
                })
                .sorted(Comparator.comparingDouble(OrchardHarvestProgressDTO::harvestedKg).reversed()
                        .thenComparing(OrchardHarvestProgressDTO::orchardName, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    /* ---------- Répartition ---------- */

    private HarvestDistributionDTO distribution(List<OrchardHarvestProgressDTO> progress, double totalKg, double unallocatedKg) {
        List<HarvestShareDTO> shares = totalKg <= 0 ? List.of() : progress.stream()
                .filter(row -> row.harvestedKg() > 0)
                .map(row -> new HarvestShareDTO(row.orchardId(), row.orchardName(), row.harvestedKg(),
                        Math.round(row.harvestedKg() / totalKg * 1000) / 10.0))
                .toList();
        return new HarvestDistributionDTO(totalKg, unallocatedKg, shares);
    }

    /* ---------- Évolution ---------- */

    static List<LocalDate[]> buckets(LocalDate start, LocalDate end, Granularity step) {
        LocalDate endExclusive = end.plusDays(1);
        LocalDate cursor = switch (step) {
            case DAY -> start;
            case WEEK -> start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> start.withDayOfMonth(1);
        };
        List<LocalDate[]> buckets = new ArrayList<>();
        while (cursor.isBefore(endExclusive) && buckets.size() <= MAX_BUCKETS) {
            LocalDate next = switch (step) {
                case DAY -> cursor.plusDays(1);
                case WEEK -> cursor.plusWeeks(1);
                case MONTH -> cursor.plusMonths(1);
            };
            // Bornes ramenées à la période demandée.
            LocalDate from = cursor.isBefore(start) ? start : cursor;
            LocalDate to = next.isAfter(endExclusive) ? endExclusive : next;
            buckets.add(new LocalDate[] { from, to });
            cursor = next;
        }
        return buckets;
    }

    private List<HarvestPeriodDTO> evolution(List<TourHarvest> tours, List<LocalDate[]> buckets) {
        List<HarvestPeriodDTO> periods = new ArrayList<>();
        for (LocalDate[] bucket : buckets) {
            double kg = 0;
            long count = 0;
            Set<UUID> orchards = new HashSet<>();
            for (TourHarvest harvest : tours) {
                LocalDate day = harvest.tour().getScheduledDate().atZone(ResourceTime.ZONE).toLocalDate();
                if (day.isBefore(bucket[0]) || !day.isBefore(bucket[1])) continue;
                kg += harvest.kg();
                if (harvest.status() == TourStatus.IN_PROGRESS || harvest.status() == TourStatus.COMPLETED) {
                    count++;
                    stops(harvest.tour()).forEach(stop -> orchards.add(orchardKey(stop)));
                }
            }
            periods.add(new HarvestPeriodDTO(bucket[0], bucket[1], round(kg), count, orchards.size()));
        }
        return periods;
    }

    /* ---------- Dernières opérations ---------- */

    private List<HarvestOperationDTO> recentOperations(List<TourHarvest> tours, List<Orchard> orchards) {
        Map<UUID, String> orchardNames = new HashMap<>();
        orchards.forEach(orchard -> orchardNames.put(orchard.getKey().getId(), orchard.getName()));
        return tours.stream()
                .sorted(Comparator.comparing(HarvestMonitoringServiceImpl::occurredAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(RECENT_OPERATIONS_LIMIT)
                .map(harvest -> {
                    Tour tour = harvest.tour();
                    // Nom copié dans l'étape, sinon nom courant du verger.
                    List<String> names = stops(tour).stream()
                            .map(stop -> stop.getOrchardName() != null ? stop.getOrchardName() : orchardNames.get(stop.getOrchardId()))
                            .filter(Objects::nonNull).distinct().toList();
                    return new HarvestOperationDTO(tour.getId(), tour.getStatus(), names, tour.getTeamLeaderName(),
                            tour.getScheduledDate(), occurredAt(harvest), harvest.kg() > 0 ? harvest.kg() : null,
                            harvest.allocated());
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

    private static List<TourStop> stops(Tour tour) {
        return tour.getStops() == null ? List.of() : tour.getStops();
    }

    /** Identifiant du verger ; à défaut (anciennes étapes), un identifiant stable dérivé du nom. */
    private static UUID orchardKey(TourStop stop) {
        if (stop.getOrchardId() != null) return stop.getOrchardId();
        String name = stop.getOrchardName() == null ? "" : stop.getOrchardName().trim().toLowerCase();
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static long count(List<TourHarvest> tours, TourStatus status) {
        return tours.stream().filter(t -> t.status() == status).count();
    }

    private static boolean positive(Double value) {
        return value != null && value > 0;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
