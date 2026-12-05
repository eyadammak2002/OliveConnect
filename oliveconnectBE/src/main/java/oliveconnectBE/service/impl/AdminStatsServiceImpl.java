package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import static oliveconnectBE.config.Lang.tr;
import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.AdminStatsDtos.ActivityPointDTO;
import oliveconnectBE.dto.AdminStatsDtos.ActivityStatus;
import oliveconnectBE.dto.AdminStatsDtos.AdminStatsResponse;
import oliveconnectBE.dto.AdminStatsDtos.CollecteBucketDTO;
import oliveconnectBE.dto.AdminStatsDtos.CollecteItemDTO;
import oliveconnectBE.dto.AdminStatsDtos.CollectesDTO;
import oliveconnectBE.dto.AdminStatsDtos.InsightDTO;
import oliveconnectBE.dto.AdminStatsDtos.InsightSeverity;
import oliveconnectBE.dto.AdminStatsDtos.KpiDTO;
import oliveconnectBE.dto.AdminStatsDtos.KpisDTO;
import oliveconnectBE.dto.AdminStatsDtos.MillOptionDTO;
import oliveconnectBE.dto.AdminStatsDtos.OrchardRankDTO;
import oliveconnectBE.dto.AdminStatsDtos.OrchardsDTO;
import oliveconnectBE.dto.AdminStatsDtos.PeriodType;
import oliveconnectBE.dto.AdminStatsDtos.PressoirStatsDTO;
import oliveconnectBE.dto.AdminStatsDtos.PressoirsDTO;
import oliveconnectBE.dto.AdminStatsDtos.QualityDTO;
import oliveconnectBE.dto.AdminStatsDtos.QualityPointDTO;
import oliveconnectBE.dto.AdminStatsDtos.QualityShareDTO;
import oliveconnectBE.dto.AdminStatsDtos.StatsFiltersDTO;
import oliveconnectBE.dto.AdminStatsDtos.StatsPeriodDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.ReceiptStatus;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.exception.InvalidStatsQueryException;
import oliveconnectBE.service.interfaces.AdminStatsService;
import org.springframework.beans.factory.annotation.Value;
import oliveconnectBE.config.CacheConfig;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;

/**
 * les Statistiques de l'administrateur. Cassandra n'agrège pas sur plusieurs partitions : chaque lecture est
 * bornée à la période (plage sur la colonne de tri scheduled_date de tours_all ; IN sur les partitions
 * pressoir × jour de receipts_by_mill_day, par lots), puis les sommes et comptages sont faits ici.
 * Une quantité sans saisie reste {@code null} (non renseignée) : elle n'est jamais assimilée à 0.
 * la Quantité récoltée : règle commune {@link HarvestQuantities} ; quantité réceptionnée : réceptions au pressoir.
 */
@Service
public class AdminStatsServiceImpl implements AdminStatsService {

    static final int MAX_CUSTOM_DAYS = 731;
    static final int MAX_DAY_BUCKETS = 92;
    /**
     * Nombre maximal de partitions (pressoir × jour) par requête IN. Astra DB applique le garde-fou
     * {@code partition_keys_in_select_failure_threshold = 20} : au-delà, la requête est rejetée
     * (« selects N partitions keys - more than the maximum allowed 20 »). Avec 3 pressoirs, un lot de 25 donnait
     * 3 × 8 = 24 partitions : toute période de plus de 7 jours (saison, année, personnalisée) échouait.
     */
    static final int MAX_PARTITIONS_PER_QUERY = 20;
    /** Lectures simultanées de lots de réceptions (pool partagé, threads démons). */
    static final int RECEIPT_READ_PARALLELISM = 8;
    private static final ExecutorService RECEIPT_READERS = Executors.newFixedThreadPool(RECEIPT_READ_PARALLELISM, runnable -> {
        Thread thread = new Thread(runnable, "stats-receipts");
        thread.setDaemon(true);
        return thread;
    });
    static final int MAX_DURATION_SAMPLES = 200;
    static final int MAX_COLLECTE_ITEMS = 1000;
    /**
     * Horizon (jours après la fin de la période) des tournées planifiées plus tard mais démarrées ou terminées
     * pendant la période : elles sont lues puis rattachées au jour réel de l'opération (voir {@link #day(Tour)}).
     */
    static final int EARLY_OPERATION_DAYS = 92;
    /** Écart (en points) de la part de bonne qualité au-delà duquel un insight est produit. */
    static final double QUALITY_CHANGE_POINTS = 5;
    static final Map<ReceiptQuality, String> QUALITY_LABELS = Map.of(
            ReceiptQuality.EXCELLENT, "Excellente",
            ReceiptQuality.GOOD, "Bonne",
            ReceiptQuality.AVERAGE, "Moyenne",
            ReceiptQuality.POOR, "Faible");

    private final TourAllRepository tourAllRepository;
    private final ReceiptByMillDayRepository receiptRepository;
    private final MillRepository millRepository;
    private final OrchardRepository orchardRepository;
    private final TourDurations tourDurations;
    private final MonthDay seasonStart;
    private final MonthDay seasonEnd;
    private final double productionChangeThreshold;
    private final double loadThreshold;

    public AdminStatsServiceImpl(TourAllRepository tourAllRepository, ReceiptByMillDayRepository receiptRepository,
                                 MillRepository millRepository, OrchardRepository orchardRepository,
                                 TourDurations tourDurations,
                                 @Value("${app.season.start:09-01}") String seasonStart,
                                 @Value("${app.season.end:01-31}") String seasonEnd,
                                 @Value("${app.stats.production-change-threshold:15}") double productionChangeThreshold,
                                 @Value("${app.stats.pressoir-saturation-threshold:90}") double loadThreshold) {
        this.tourAllRepository = tourAllRepository;
        this.receiptRepository = receiptRepository;
        this.millRepository = millRepository;
        this.orchardRepository = orchardRepository;
        this.tourDurations = tourDurations;
        this.seasonStart = MonthDay.parse("--" + seasonStart);
        this.seasonEnd = MonthDay.parse("--" + seasonEnd);
        this.productionChangeThreshold = productionChangeThreshold;
        this.loadThreshold = loadThreshold;
    }

    /**
     * Mis en cache ({@value CacheConfig#ADMIN_STATS}) : la clé contient le jour courant et la langue, partagée avec
     * {@link #stats(String, String, String, String, UUID, LocalDate)} (appel interne, non intercepté).
     */
    @Override
    @Cacheable(cacheNames = CacheConfig.ADMIN_STATS,
            key = "T(oliveconnectBE.service.impl.AdminStatsServiceImpl).cacheKey(#period, #from, #to, #granularity, #millId, "
                    + "T(java.time.LocalDate).now(T(oliveconnectBE.config.ResourceTime).ZONE))")
    public AdminStatsResponse stats(String period, String from, String to, String granularity, UUID millId) {
        return stats(period, from, to, granularity, millId, LocalDate.now(ResourceTime.ZONE));
    }

    /** Statistiques de la coopérative au jour {@code today} (utilisé aussi par les statistiques par rôle). */
    @Cacheable(cacheNames = CacheConfig.ADMIN_STATS,
            key = "T(oliveconnectBE.service.impl.AdminStatsServiceImpl).cacheKey(#period, #from, #to, #granularity, #millId, #today)")
    public AdminStatsResponse stats(String period, String from, String to, String granularity, UUID millId, LocalDate today) {
        StatsPeriodDTO range = resolvePeriod(period, from, to, granularity, today);

        List<Mill> allMills = new ArrayList<>();
        millRepository.findAll().forEach(allMills::add);
        allMills.sort(Comparator.comparing(Mill::getName, Comparator.nullsLast(String::compareToIgnoreCase)));
        List<Mill> mills = allMills;
        if (millId != null) {
            mills = allMills.stream().filter(m -> millId.equals(m.getId())).toList();
            if (mills.isEmpty()) throw new InvalidStatsQueryException(tr("Pressoir inconnu.", "Unknown mill."));
        }
        Predicate<Tour> millFilter = millId == null ? t -> true : t -> millId.equals(t.getPressoirId());

        // Toutes les collectes (annulées comprises, pour la répartition par statut) ; le reste exclut les annulées.
        List<Tour> allTours = loadTours(range.from(), range.to()).stream().filter(millFilter).toList();
        List<Tour> previousAllTours = loadTours(range.previousFrom(), range.previousTo()).stream().filter(millFilter).toList();
        List<Tour> tours = active(allTours);
        List<Tour> previousTours = active(previousAllTours);
        List<ReceiptByMillDay> receipts = loadReceipts(mills, range.from(), range.to());
        List<ReceiptByMillDay> previousReceipts = loadReceipts(mills, range.previousFrom(), range.previousTo());
        List<Orchard> orchards = new ArrayList<>();
        orchardRepository.findAll().forEach(orchards::add);

        List<LocalDate[]> buckets = HarvestMonitoringServiceImpl.buckets(range.from(), range.to(), range.granularity());
        List<LocalDate[]> previousBuckets = HarvestMonitoringServiceImpl.buckets(range.previousFrom(), range.previousTo(), range.granularity());
        long days = days(range.from(), range.to());

        KpisDTO kpis = kpis(tours, previousTours, receipts, previousReceipts, orchards.size(), buckets);
        OrchardsDTO orchardStats = orchards(tours, previousTours, orchards);
        PressoirsDTO pressoirs = pressoirs(mills, tours, receipts, days);
        QualityDTO quality = quality(receipts, previousReceipts, buckets);
        CollectesDTO collectes = collectes(allTours, previousTours, buckets, today);

        StatsPeriodDTO resolved = new StatsPeriodDTO(range.type(), range.from(), range.to(), range.previousFrom(),
                range.previousTo(), range.granularity(), Instant.now(), dataUpdatedAt(allTours, receipts));
        return new AdminStatsResponse(resolved,
                new StatsFiltersDTO(millId, allMills.stream().map(m -> new MillOptionDTO(m.getId(), m.getName(), m.isActive())).toList()),
                kpis,
                activity(tours, previousTours, receipts, previousReceipts, buckets, previousBuckets),
                orchardStats, pressoirs, quality, collectes,
                insights(kpis, orchardStats, pressoirs, quality, collectes, receipts));
    }

    /**
     * Clé du cache des statistiques : paramètres normalisés, jour courant (les périodes relatives en dépendent) et
     * langue (libellés des insights calculés par le serveur). Ex. {@code season|-|-|-|-|2026-12-04|fr}.
     */
    public static String cacheKey(String period, String from, String to, String granularity, UUID millId, LocalDate today) {
        return String.join("|", norm(period), norm(from), norm(to), norm(granularity),
                millId == null ? "-" : millId.toString(), String.valueOf(today), oliveconnectBE.config.Lang.en() ? "en" : "fr");
    }

    private static String norm(String value) {
        return value == null || value.isBlank() ? "-" : value.trim().toLowerCase(Locale.ROOT);
    }

    /* ---------- Période ---------- */

    StatsPeriodDTO resolvePeriod(String period, String fromParam, String toParam, String granularityParam, LocalDate today) {
        String type = period == null || period.isBlank() ? "season" : period.trim().toLowerCase(Locale.ROOT);
        boolean hasDates = notBlank(fromParam) || notBlank(toParam);
        if (!"custom".equals(type) && hasDates) {
            throw new InvalidStatsQueryException(tr("Les paramètres from et to ne sont acceptés qu'avec period=custom.", "The from and to parameters are only accepted with period=custom."));
        }
        LocalDate start;
        LocalDate end;
        LocalDate previousStart;
        LocalDate previousEnd;
        PeriodType periodType;
        switch (type) {
            case "week" -> {
                periodType = PeriodType.WEEK;
                start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                end = today;
                previousStart = start.minusWeeks(1);
                previousEnd = end.minusWeeks(1);
            }
            case "month" -> {
                periodType = PeriodType.MONTH;
                start = today.withDayOfMonth(1);
                end = today;
                previousStart = start.minusMonths(1);
                LocalDate previousMonthEnd = previousStart.with(TemporalAdjusters.lastDayOfMonth());
                previousEnd = previousStart.plusDays(ChronoUnit.DAYS.between(start, end));
                if (previousEnd.isAfter(previousMonthEnd)) previousEnd = previousMonthEnd;
            }
            case "season" -> {
                periodType = PeriodType.SEASON;
                LocalDate[] season = currentSeason(today);
                start = season[0];
                end = season[1].isAfter(today) ? today : season[1];
                previousStart = start.minusYears(1);
                previousEnd = end.minusYears(1);
            }
            case "year" -> {
                periodType = PeriodType.YEAR;
                start = today.withDayOfYear(1);
                end = today;
                previousStart = start.minusYears(1);
                previousEnd = end.minusYears(1);
            }
            case "30d" -> {
                periodType = PeriodType.LAST_30_DAYS;
                start = today.minusDays(29);
                end = today;
                previousStart = start.minusDays(30);
                previousEnd = start.minusDays(1);
            }
            case "custom" -> {
                periodType = PeriodType.CUSTOM;
                if (!notBlank(fromParam) || !notBlank(toParam)) {
                    throw new InvalidStatsQueryException(tr("Les paramètres from et to sont obligatoires avec period=custom.", "The from and to parameters are required with period=custom."));
                }
                start = parseDate(fromParam, "from");
                end = parseDate(toParam, "to");
                if (end.isBefore(start)) {
                    throw new InvalidStatsQueryException(tr("La date de fin doit être postérieure ou égale à la date de début.", "The end date must be on or after the start date."));
                }
                long length = days(start, end);
                if (length > MAX_CUSTOM_DAYS) {
                    throw new InvalidStatsQueryException("La période ne peut pas dépasser " + MAX_CUSTOM_DAYS + " jours.");
                }
                previousStart = start.minusDays(length);
                previousEnd = start.minusDays(1);
            }
            default -> throw new InvalidStatsQueryException(
                    tr("Période inconnue : utilisez week, month, season, year, 30d ou custom.", "Unknown period: use week, month, season, year, 30d or custom."));
        }
        Granularity granularity = resolveGranularity(granularityParam, start, end);
        return new StatsPeriodDTO(periodType, start, end, previousStart, previousEnd, granularity, null, null);
    }

    private static Granularity resolveGranularity(String value, LocalDate start, LocalDate end) {
        long length = days(start, end);
        if (!notBlank(value)) {
            return length <= 31 ? Granularity.DAY : length <= 184 ? Granularity.WEEK : Granularity.MONTH;
        }
        Granularity granularity;
        try {
            granularity = Granularity.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidStatsQueryException(tr("Granularité inconnue : utilisez day, week ou month.", "Unknown granularity: use day, week or month."));
        }
        if (granularity == Granularity.DAY && length > MAX_DAY_BUCKETS) {
            throw new InvalidStatsQueryException("La granularité « jour » est limitée aux périodes de " + MAX_DAY_BUCKETS + " jours.");
        }
        return granularity;
    }

    /** Campagne contenant {@code today}, sinon la dernière commencée. Gère les campagnes à cheval sur deux années. */
    LocalDate[] currentSeason(LocalDate today) {
        boolean crossesYear = seasonEnd.isBefore(seasonStart);
        LocalDate start = seasonStart.atYear(today.getYear());
        if (start.isAfter(today)) start = start.minusYears(1);
        LocalDate end = seasonEnd.atYear(start.getYear() + (crossesYear ? 1 : 0));
        return new LocalDate[]{start, end};
    }

    private static LocalDate parseDate(String value, String name) {
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new InvalidStatsQueryException("Le paramètre " + name + " doit être une date au format YYYY-MM-DD.");
        }
    }

    /* ---------- Chargement borné ---------- */

    /**
     * Tournées dont l'opération ({@link #day(Tour)}) a lieu dans [first, last]. La lecture s'étend jusqu'à
     * {@value #EARLY_OPERATION_DAYS} jours après {@code last} : une tournée planifiée plus tard mais déjà démarrée ou
     * terminée pendant la période en fait partie (sinon sa récolte n'apparaissait dans aucune période).
     */
    List<Tour> loadTours(LocalDate first, LocalDate last) {
        Instant from = first.atStartOfDay(ResourceTime.ZONE).toInstant();
        Instant toExclusive = last.plusDays(1 + EARLY_OPERATION_DAYS).atStartOfDay(ResourceTime.ZONE).toInstant();
        return operatedWithin(tourAllRepository.findByScopeBetween(TourProjectionWriter.ALL_SCOPE, from, toExclusive).stream()
                .map(TourProjectionWriter::fromAll), first, last);
    }

    /** Tournées valides (statut et date planifiée) dont le jour d'opération est dans [first, last]. */
    static List<Tour> operatedWithin(java.util.stream.Stream<Tour> tours, LocalDate first, LocalDate last) {
        return tours
                .filter(tour -> tour.getStatus() != null && tour.getScheduledDate() != null)
                .filter(tour -> !day(tour).isBefore(first) && !day(tour).isAfter(last))
                .toList();
    }

    static List<Tour> active(List<Tour> tours) {
        return tours.stream().filter(t -> t.getStatus() != TourStatus.CANCELLED).toList();
    }

    /**
     * Réceptions des partitions (pressoir × jour) de la période, par lots de {@value #MAX_PARTITIONS_PER_QUERY}.
     * Les lots sont lus en parallèle (au plus {@value #RECEIPT_READ_PARALLELISM} à la fois) : sur une année, une lecture
     * séquentielle enchaînait une centaine d'allers-retours vers Astra. L'ordre des lots est conservé.
     */
    List<ReceiptByMillDay> loadReceipts(List<Mill> mills, LocalDate first, LocalDate last) {
        if (mills.isEmpty()) return List.of();
        List<UUID> allIds = mills.stream().map(Mill::getId).toList();
        // Lots de pressoirs puis de jours : pressoirs × jours ne dépasse jamais MAX_PARTITIONS_PER_QUERY.
        List<Map.Entry<List<UUID>, List<LocalDate>>> batches = new ArrayList<>();
        for (int i = 0; i < allIds.size(); i += MAX_PARTITIONS_PER_QUERY) {
            List<UUID> millIds = allIds.subList(i, Math.min(i + MAX_PARTITIONS_PER_QUERY, allIds.size()));
            int daysPerQuery = Math.max(1, MAX_PARTITIONS_PER_QUERY / millIds.size());
            List<LocalDate> chunk = new ArrayList<>();
            for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
                chunk.add(day);
                if (chunk.size() == daysPerQuery) {
                    batches.add(Map.entry(millIds, chunk));
                    chunk = new ArrayList<>();
                }
            }
            if (!chunk.isEmpty()) batches.add(Map.entry(millIds, chunk));
        }
        List<ReceiptByMillDay> receipts = new ArrayList<>();
        if (batches.size() == 1) {
            receipts.addAll(receiptRepository.findByMillsAndDays(batches.get(0).getKey(), batches.get(0).getValue()));
            return receipts;
        }
        List<CompletableFuture<List<ReceiptByMillDay>>> reads = batches.stream()
                .map(b -> CompletableFuture.supplyAsync(() -> receiptRepository.findByMillsAndDays(b.getKey(), b.getValue()),
                        RECEIPT_READERS))
                .toList();
        try {
            for (CompletableFuture<List<ReceiptByMillDay>> read : reads) receipts.addAll(read.join());
        } catch (CompletionException ex) {
            reads.forEach(read -> read.cancel(false));
            if (ex.getCause() instanceof RuntimeException cause) throw cause;
            throw ex;
        }
        return receipts;
    }

    static Instant dataUpdatedAt(List<Tour> tours, List<ReceiptByMillDay> receipts) {
        Instant latest = null;
        for (Tour tour : tours) latest = max(latest, tour.getUpdatedAt() != null ? tour.getUpdatedAt() : tour.getCreatedAt());
        for (ReceiptByMillDay receipt : receipts) {
            latest = max(latest, receipt.getUpdatedAt() != null ? receipt.getUpdatedAt() : receipt.getKey().getReceivedAt());
        }
        return latest;
    }

    /* ---------- Mesures de base ---------- */

    /** Quantité récoltée des collectes (règle commune {@link HarvestQuantities}) ; null si aucune n'est renseignée. */
    static Double harvestedKg(List<Tour> tours) {
        return HarvestQuantities.harvestedKg(tours);
    }

    /** Part attribuable aux vergers : somme des seules saisies par verger ; null si aucune saisie. */
    static Double orchardHarvestedKg(List<Tour> tours) {
        double sum = 0;
        boolean any = false;
        for (Tour tour : tours) {
            for (TourStop stop : stops(tour)) {
                if (stop.getHarvestedQuantity() == null) continue;
                sum += stop.getHarvestedQuantity();
                any = true;
            }
        }
        return any ? sum : null;
    }

    /** Collectes terminées dont aucune quantité récoltée n'a été enregistrée par le chef d'équipe. */
    static long completedWithoutHarvest(List<Tour> tours) {
        return tours.stream().filter(t -> t.getStatus() == TourStatus.COMPLETED && HarvestQuantities.harvestedKg(t) == null).count();
    }

    /** Réception non refusée (une réception historique sans statut est considérée comme reçue). */
    static boolean isReceived(ReceiptByMillDay receipt) {
        return receipt.getStatus() != ReceiptStatus.REFUSED;
    }

    static double receivedKg(List<ReceiptByMillDay> receipts) {
        return receipts.stream().filter(AdminStatsServiceImpl::isReceived).mapToDouble(ReceiptByMillDay::getWeightKg).sum();
    }

    /** Acidité moyenne pondérée par le poids des réceptions non refusées mesurées ; null sans mesure. */
    static Double averageAcidity(List<ReceiptByMillDay> receipts) {
        double weight = 0;
        double sum = 0;
        for (ReceiptByMillDay receipt : receipts) {
            if (!isReceived(receipt) || receipt.getAcidityPercent() == null || receipt.getWeightKg() <= 0) continue;
            weight += receipt.getWeightKg();
            sum += receipt.getAcidityPercent() * receipt.getWeightKg();
        }
        return weight > 0 ? Math.round(sum / weight * 100) / 100.0 : null;
    }

    /* ---------- Indicateurs ---------- */

    KpisDTO kpis(List<Tour> tours, List<Tour> previousTours, List<ReceiptByMillDay> receipts,
                         List<ReceiptByMillDay> previousReceipts, int orchardCount, List<LocalDate[]> buckets) {
        long withoutHarvest = completedWithoutHarvest(tours);
        KpiDTO harvested = kpi(tonnes(harvestedKg(tours)), null, tonnes(harvestedKg(previousTours)),
                buckets.stream().map(b -> tonnes(harvestedKg(inTours(tours, b)))).toList(),
                withoutHarvest > 0 ? withoutHarvest + tr(" collecte(s) terminée(s) sans quantité récoltée saisie", " completed collection(s) without a recorded harvested quantity") : null);

        Double received = receipts.isEmpty() ? 0.0 : tonnes(receivedKg(receipts));
        KpiDTO receivedKpi = kpi(received, null, previousReceipts.isEmpty() ? null : tonnes(receivedKg(previousReceipts)),
                buckets.stream().map(b -> tonnes(receivedKg(inReceipts(receipts, b)))).toList(), null);

        KpiDTO collectes = kpi((double) countStatus(tours, TourStatus.COMPLETED), (double) tours.size(),
                previousTours.isEmpty() ? null : (double) countStatus(previousTours, TourStatus.COMPLETED),
                buckets.stream().map(b -> (double) countStatus(inTours(tours, b), TourStatus.COMPLETED)).toList(), null);

        KpiDTO orchards = kpi((double) activeOrchards(tours).size(), (double) orchardCount,
                previousTours.isEmpty() ? null : (double) activeOrchards(previousTours).size(),
                buckets.stream().map(b -> (double) activeOrchards(inTours(tours, b)).size()).toList(), null);
        return new KpisDTO(harvested, receivedKpi, collectes, orchards);
    }

    static KpiDTO kpi(Double value, Double total, Double previous, List<Double> sparkline, String coverage) {
        Double change = value == null || previous == null ? null : variation(value, previous);
        return new KpiDTO(value, total, previous, change, sparkline, coverage);
    }

    /** Variation en % arrondie à 0,1. Deux valeurs nulles : 0 ; précédente nulle seule : null (non comparable). */
    static Double variation(double current, double previous) {
        if (previous == 0) return current == 0 ? 0.0 : null;
        return round1((current - previous) / previous * 100);
    }

    /* ---------- Activité ---------- */

    List<ActivityPointDTO> activity(List<Tour> tours, List<Tour> previousTours, List<ReceiptByMillDay> receipts,
                                            List<ReceiptByMillDay> previousReceipts, List<LocalDate[]> buckets,
                                            List<LocalDate[]> previousBuckets) {
        // Une série précédente n'est tracée que si la période précédente contient cette donnée.
        boolean previousHarvest = harvestedKg(previousTours) != null;
        List<ActivityPointDTO> points = new ArrayList<>();
        for (int i = 0; i < buckets.size(); i++) {
            LocalDate[] b = buckets.get(i);
            LocalDate[] p = i < previousBuckets.size() ? previousBuckets.get(i) : null;
            List<Tour> current = inTours(tours, b);
            List<Tour> before = p == null ? List.of() : inTours(previousTours, p);
            points.add(new ActivityPointDTO(b[0], b[1].minusDays(1),
                    tonnes(harvestedKg(current)), tonnes(receivedKg(inReceipts(receipts, b))),
                    countStatus(current, TourStatus.COMPLETED),
                    p != null && previousHarvest ? zeroIfAbsent(tonnes(harvestedKg(before))) : null,
                    p != null && !previousReceipts.isEmpty() ? tonnes(receivedKg(inReceipts(previousReceipts, p))) : null,
                    p != null && !previousTours.isEmpty() ? countStatus(before, TourStatus.COMPLETED) : null));
        }
        return points;
    }

    /** Dans une série comparée connue, un intervalle sans saisie vaut 0 (la période a bien été mesurée). */
    private static Double zeroIfAbsent(Double value) {
        return value == null ? 0.0 : value;
    }

    /* ---------- Vergers ---------- */

    private static final class OrchardAccumulator {
        String stopName;
        double kg;
        boolean hasHarvest;
        double estimatedKg;
        boolean hasEstimate;
        long collectes;
        long completed;
        LocalDate lastDay;
    }

    OrchardsDTO orchards(List<Tour> tours, List<Tour> previousTours, List<Orchard> orchards) {
        Map<UUID, Orchard> byId = new HashMap<>();
        orchards.forEach(o -> byId.put(o.getKey().getId(), o));
        Map<UUID, OrchardAccumulator> current = accumulate(tours);
        Map<UUID, OrchardAccumulator> previous = accumulate(previousTours);
        Double totalKg = orchardHarvestedKg(tours);

        Set<UUID> ids = new HashSet<>(current.keySet());
        ids.addAll(previous.keySet());
        List<OrchardRankDTO> ranking = new ArrayList<>();
        for (UUID id : ids) {
            OrchardAccumulator now = current.get(id);
            OrchardAccumulator before = previous.get(id);
            Orchard orchard = byId.get(id);
            String name = orchard != null && notBlank(orchard.getName()) ? orchard.getName()
                    : now != null && now.stopName != null ? now.stopName : before != null ? before.stopName : null;
            Double kg = now != null && now.hasHarvest ? now.kg : null;
            Double previousKg = before != null && before.hasHarvest ? before.kg : null;
            Double tonnesNow = tonnes(kg);
            Double tonnesBefore = tonnes(previousKg);
            ranking.add(new OrchardRankDTO(id, name, orchard != null ? orchard.getFarmerName() : null,
                    orchard != null && notBlank(orchard.getGovernorate()) ? orchard.getGovernorate() : null,
                    tonnesNow, now != null && now.hasEstimate ? tonnes(now.estimatedKg) : null,
                    now != null ? now.collectes : 0, now != null ? now.completed : 0,
                    kg != null && totalKg != null ? percent(kg, totalKg) : null,
                    tonnesBefore, orchardVariation(now, tonnesNow, tonnesBefore),
                    now != null ? now.lastDay : before.lastDay,
                    now != null ? ActivityStatus.ACTIVE : ActivityStatus.INACTIVE));
        }
        ranking.sort(Comparator.comparing(OrchardRankDTO::harvestedTonnes, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(OrchardRankDTO::collectes, Comparator.reverseOrder())
                .thenComparing(OrchardRankDTO::name, Comparator.nullsLast(String::compareToIgnoreCase)));
        long withHarvest = current.values().stream().filter(a -> a.hasHarvest).count();
        return new OrchardsDTO(tonnes(totalKg), orchards.size(), current.size(), withHarvest, ranking);
    }

    /**
     * Évolution d'un verger : actif sans saisie → non comparable (null, la récolte est inconnue) ; sans aucune
     * collecte sur la période → rien n'a été récolté via la coopérative, la baisse est réelle.
     */
    private static Double orchardVariation(OrchardAccumulator now, Double tonnesNow, Double tonnesBefore) {
        if (tonnesBefore == null) return null;
        if (now == null) return variation(0, tonnesBefore);
        return tonnesNow == null ? null : variation(tonnesNow, tonnesBefore);
    }

    private static Map<UUID, OrchardAccumulator> accumulate(List<Tour> tours) {
        Map<UUID, OrchardAccumulator> map = new LinkedHashMap<>();
        for (Tour tour : tours) {
            Set<UUID> seen = new HashSet<>();
            for (TourStop stop : stops(tour)) {
                if (stop.getOrchardId() == null) continue;
                OrchardAccumulator acc = map.computeIfAbsent(stop.getOrchardId(), k -> new OrchardAccumulator());
                if (acc.stopName == null) acc.stopName = stop.getOrchardName();
                if (stop.getHarvestedQuantity() != null) {
                    acc.kg += stop.getHarvestedQuantity();
                    acc.hasHarvest = true;
                }
                if (stop.getEstimatedQuantity() != null) {
                    acc.estimatedKg += stop.getEstimatedQuantity();
                    acc.hasEstimate = true;
                }
                if (seen.add(stop.getOrchardId())) {
                    acc.collectes++;
                    if (tour.getStatus() == TourStatus.COMPLETED) acc.completed++;
                    LocalDate day = day(tour);
                    if (acc.lastDay == null || day.isAfter(acc.lastDay)) acc.lastDay = day;
                }
            }
        }
        return map;
    }

    /* ---------- Pressoirs ---------- */

    PressoirsDTO pressoirs(List<Mill> mills, List<Tour> tours, List<ReceiptByMillDay> receipts, long days) {
        Map<UUID, List<ReceiptByMillDay>> byMill = new HashMap<>();
        receipts.forEach(r -> byMill.computeIfAbsent(r.getKey().getMillId(), k -> new ArrayList<>()).add(r));
        Map<UUID, Long> toursByMill = new HashMap<>();
        tours.forEach(t -> { if (t.getPressoirId() != null) toursByMill.merge(t.getPressoirId(), 1L, Long::sum); });
        List<PressoirStatsDTO> items = new ArrayList<>();
        double totalCapacityKg = 0;
        double totalReceivedKg = 0;
        for (Mill mill : mills) {
            List<ReceiptByMillDay> own = byMill.getOrDefault(mill.getId(), List.of());
            long collectes = toursByMill.getOrDefault(mill.getId(), 0L);
            if (!mill.isActive() && own.isEmpty() && collectes == 0) continue;
            double received = receivedKg(own);
            double refused = own.stream().filter(r -> !isReceived(r)).mapToDouble(ReceiptByMillDay::getWeightKg).sum();
            double capacityKg = Math.max(0, mill.getDailyCapacityKg()) * days;
            totalCapacityKg += capacityKg;
            totalReceivedKg += received;
            items.add(new PressoirStatsDTO(mill.getId(), mill.getName(), mill.isActive(), collectes, own.size(),
                    own.stream().filter(r -> !isReceived(r)).count(), tonnes(received), tonnes(refused), tonnes(capacityKg),
                    capacityKg > 0 ? round1(received / capacityKg * 100) : null,
                    capacityKg > 0 ? tonnes(Math.max(0, capacityKg - received)) : null,
                    tonnes(Math.max(0, mill.getDailyCapacityKg())), tonnes(Math.max(0, mill.getAvailableCapacityKg())),
                    mill.getCapacityUpdatedAt(), averageAcidity(own)));
        }
        items.sort(Comparator.comparing(PressoirStatsDTO::receivedTonnes, Comparator.reverseOrder())
                .thenComparing(PressoirStatsDTO::name, Comparator.nullsLast(String::compareToIgnoreCase)));
        Double average = items.stream().map(PressoirStatsDTO::loadPercent).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).average().stream().mapToObj(AdminStatsServiceImpl::round1)
                .findFirst().orElse(null);
        UUID mostLoaded = items.stream().filter(p -> p.loadPercent() != null && p.receivedTonnes() > 0)
                .max(Comparator.comparingDouble(PressoirStatsDTO::loadPercent)).map(PressoirStatsDTO::id).orElse(null);
        UUID mostAvailable = items.stream().filter(p -> p.active() && p.availableTonnes() > 0)
                .max(Comparator.comparingDouble(PressoirStatsDTO::availableTonnes)).map(PressoirStatsDTO::id).orElse(null);
        return new PressoirsDTO(items, tonnes(totalCapacityKg), tonnes(totalReceivedKg), average, mostLoaded, mostAvailable);
    }

    /* ---------- Qualité ---------- */

    QualityDTO quality(List<ReceiptByMillDay> receipts, List<ReceiptByMillDay> previousReceipts, List<LocalDate[]> buckets) {
        Map<ReceiptQuality, double[]> now = qualityTotals(receipts);
        Map<ReceiptQuality, double[]> before = qualityTotals(previousReceipts);
        double totalKg = now.values().stream().mapToDouble(acc -> acc[1]).sum();
        double previousKg = before.values().stream().mapToDouble(acc -> acc[1]).sum();
        long lots = now.values().stream().mapToLong(acc -> (long) acc[0]).sum();
        long previousLots = before.values().stream().mapToLong(acc -> (long) acc[0]).sum();
        List<QualityShareDTO> items = new ArrayList<>();
        ReceiptQuality dominant = null;
        for (ReceiptQuality quality : ReceiptQuality.values()) {
            double[] acc = now.get(quality);
            double[] prev = before.get(quality);
            if (acc[0] == 0 && prev[0] == 0) continue; // catégorie absente des deux périodes : non affichée
            if (acc[1] > 0 && (dominant == null || acc[1] > now.get(dominant)[1])) dominant = quality;
            items.add(new QualityShareDTO(quality.name(), qualityLabel(quality), (long) acc[0], tonnes(acc[1]),
                    percent(acc[1], totalKg), percent(acc[0], lots),
                    previousLots > 0 ? (long) prev[0] : null,
                    previousKg > 0 ? percent(prev[1], previousKg) : null,
                    previousLots > 0 ? percent(prev[0], previousLots) : null));
        }
        List<QualityPointDTO> trend = buckets.stream().map(b -> {
            List<ReceiptByMillDay> inBucket = inReceipts(receipts, b);
            Map<ReceiptQuality, double[]> totals = qualityTotals(inBucket);
            return new QualityPointDTO(b[0], b[1].minusDays(1), tonnes(receivedKg(inBucket)),
                    totals.values().stream().mapToLong(acc -> (long) acc[0]).sum(), goodShare(totals), averageAcidity(inBucket));
        }).toList();
        return new QualityDTO(lots, previousLots, tonnes(totalKg), items, dominant == null ? null : dominant.name(),
                goodShare(now), goodShare(before), averageAcidity(receipts), averageAcidity(previousReceipts), trend);
    }

    private static Map<ReceiptQuality, double[]> qualityTotals(List<ReceiptByMillDay> receipts) {
        Map<ReceiptQuality, double[]> totals = new EnumMap<>(ReceiptQuality.class);
        for (ReceiptQuality quality : ReceiptQuality.values()) totals.put(quality, new double[2]);
        for (ReceiptByMillDay receipt : receipts) {
            if (receipt.getQuality() == null) continue;
            double[] acc = totals.get(receipt.getQuality());
            acc[0]++;
            acc[1] += receipt.getWeightKg();
        }
        return totals;
    }

    private static Double goodShare(Map<ReceiptQuality, double[]> totals) {
        double total = totals.values().stream().mapToDouble(acc -> acc[1]).sum();
        if (total <= 0) return null;
        return percent(totals.get(ReceiptQuality.EXCELLENT)[1] + totals.get(ReceiptQuality.GOOD)[1], total);
    }

    /* ---------- Collectes ---------- */

    CollectesDTO collectes(List<Tour> allTours, List<Tour> previousTours, List<LocalDate[]> buckets, LocalDate today) {
        List<CollecteBucketDTO> perBucket = buckets.stream().map(b -> {
            List<Tour> inBucket = inTours(allTours, b);
            return new CollecteBucketDTO(b[0], b[1].minusDays(1), countStatus(inBucket, TourStatus.COMPLETED),
                    countStatus(inBucket, TourStatus.IN_PROGRESS), countStatus(inBucket, TourStatus.PLANNED),
                    countStatus(inBucket, TourStatus.CANCELLED));
        }).toList();
        List<Tour> tours = active(allTours);
        long completed = countStatus(tours, TourStatus.COMPLETED);
        long previousCompleted = countStatus(previousTours, TourStatus.COMPLETED);
        List<CollecteItemDTO> items = allTours.stream()
                .sorted(Comparator.comparing(Tour::getScheduledDate).reversed())
                .limit(MAX_COLLECTE_ITEMS)
                .map(t -> new CollecteItemDTO(t.getId(), day(t), t.getStatus(),
                        stops(t).stream().map(TourStop::getOrchardName).filter(Objects::nonNull).distinct().toList(),
                        t.getTeamLeaderName(), t.getPressoirName(),
                        tonnes(HarvestQuantities.harvestedKg(t)),
                        isOverdue(t, today)))
                .toList();
        List<Long> durations = tourDurations.completedDurationsSeconds(tours, MAX_DURATION_SAMPLES);
        return new CollectesDTO(completed, countStatus(tours, TourStatus.IN_PROGRESS), countStatus(tours, TourStatus.PLANNED),
                countStatus(allTours, TourStatus.CANCELLED), allTours.size(), tours.stream().filter(t -> isOverdue(t, today)).count(),
                tours.isEmpty() ? null : round1(completed * 100.0 / tours.size()),
                previousTours.isEmpty() ? null : previousCompleted,
                previousTours.isEmpty() ? null : round1(previousCompleted * 100.0 / previousTours.size()),
                TourDurations.averageMinutes(durations), durations.size(), tonnes(harvestedKg(tours)),
                completedWithoutHarvest(tours),
                perBucket, items);
    }

    /** Date prévue dépassée (avant aujourd'hui) et collecte ni terminée ni annulée. */
    private static boolean isOverdue(Tour tour, LocalDate today) {
        return (tour.getStatus() == TourStatus.PLANNED || tour.getStatus() == TourStatus.IN_PROGRESS) && scheduledDay(tour).isBefore(today);
    }

    /* ---------- Insights (règles métier sur les agrégats ci-dessus) ---------- */

    List<InsightDTO> insights(KpisDTO kpis, OrchardsDTO orchards, PressoirsDTO pressoirs, QualityDTO quality,
                                      CollectesDTO collectes, List<ReceiptByMillDay> receipts) {
        List<InsightDTO> insights = new ArrayList<>();
        KpiDTO harvested = kpis.harvested();
        Double change = harvested.variationPercent();
        if (change != null && harvested.previous() != null && harvested.previous() > 0) {
            String detail = tr(fr2(harvested.value()) + " t récoltées contre " + fr2(harvested.previous()) + " t sur la période précédente.",
                    fr2(harvested.value()) + " t harvested vs " + fr2(harvested.previous()) + " t in the previous period.");
            if (change >= productionChangeThreshold) {
                insights.add(new InsightDTO("PRODUCTION_UP", InsightSeverity.SUCCESS, tr("Production en hausse", "Production up"),
                        detail, signed(change) + pctSuffix(), "/harvest-monitoring"));
            } else if (change <= -productionChangeThreshold) {
                insights.add(new InsightDTO("PRODUCTION_DOWN", InsightSeverity.WARNING, tr("Production en baisse", "Production down"),
                        detail, signed(change) + pctSuffix(), "/harvest-monitoring"));
            } else {
                insights.add(new InsightDTO("PRODUCTION_STABLE", InsightSeverity.INFO, tr("Production stable", "Production stable"),
                        detail, signed(change) + pctSuffix(), "/harvest-monitoring"));
            }
        }

        orchards.ranking().stream().filter(o -> o.harvestedTonnes() != null && o.harvestedTonnes() > 0).findFirst().ifPresent(top ->
                insights.add(new InsightDTO("TOP_ORCHARD", InsightSeverity.INFO, tr("Verger le plus productif", "Most productive orchard"),
                        tr(Objects.requireNonNullElse(top.name(), "Un verger") + " représente " + fr1(top.contributionPercent())
                                + " % de la quantité récoltée saisie (" + top.collectes() + " collecte" + (top.collectes() > 1 ? "s" : "") + ").",
                           Objects.requireNonNullElse(top.name(), "An orchard") + " accounts for " + fr1(top.contributionPercent())
                                + "% of the recorded harvested quantity (" + top.collectes() + " collection" + (top.collectes() > 1 ? "s" : "") + ")."),
                        fr2(top.harvestedTonnes()) + " t", "/orchard-map")));

        long inactive = orchards.ranking().stream().filter(o -> o.status() == ActivityStatus.INACTIVE).count();
        if (inactive > 0) {
            insights.add(new InsightDTO("ORCHARDS_INACTIVE", InsightSeverity.WARNING, tr("Vergers sans activité", "Inactive orchards"),
                    tr(inactive + (inactive > 1 ? " vergers actifs sur la période précédente n'ont" : " verger actif sur la période précédente n'a")
                            + " aucune collecte sur cette période.",
                       inactive + (inactive > 1 ? " orchards active in the previous period have" : " orchard active in the previous period has")
                            + " no collection in this period."), String.valueOf(inactive), "/orchard-map"));
        }

        if (collectes.completionRatePercent() != null) {
            long nonCancelled = collectes.completed() + collectes.inProgress() + collectes.planned();
            String comparison = collectes.previousCompletionRatePercent() == null ? ""
                    : tr(" (période précédente : " + fr1(collectes.previousCompletionRatePercent()) + " %)",
                         " (previous period: " + fr1(collectes.previousCompletionRatePercent()) + "%)");
            insights.add(new InsightDTO("COLLECTES_COMPLETION", InsightSeverity.INFO, tr("Collectes terminées", "Completed collections"),
                    tr(collectes.completed() + " collecte" + (collectes.completed() > 1 ? "s" : "") + " terminée"
                            + (collectes.completed() > 1 ? "s" : "") + " sur " + nonCancelled + " non annulée"
                            + (nonCancelled > 1 ? "s" : "") + comparison + ".",
                       collectes.completed() + " collection" + (collectes.completed() > 1 ? "s" : "") + " completed out of "
                            + nonCancelled + " non-cancelled" + comparison + "."),
                    pct(collectes.completionRatePercent()), "/collection-supervision"));
        }
        if (collectes.overdue() > 0) {
            insights.add(new InsightDTO("COLLECTES_OVERDUE", InsightSeverity.WARNING, tr("Collectes à surveiller", "Collections to watch"),
                    tr(collectes.overdue() + (collectes.overdue() > 1 ? " collectes dont la date prévue est dépassée ne sont pas terminées."
                            : " collecte dont la date prévue est dépassée n'est pas terminée."),
                       collectes.overdue() + (collectes.overdue() > 1 ? " collections past their scheduled date are not completed."
                            : " collection past its scheduled date is not completed.")),
                    String.valueOf(collectes.overdue()), "/collection-supervision"));
        }
        if (collectes.completedWithoutQuantity() > 0) {
            insights.add(new InsightDTO("HARVEST_QUANTITY_MISSING", InsightSeverity.WARNING, tr("Quantités récoltées non saisies", "Harvested quantities not recorded"),
                    tr(collectes.completedWithoutQuantity() + " collecte(s) terminée(s) sans quantité récoltée saisie par le chef "
                            + "d'équipe : la production récoltée est incomplète.",
                       collectes.completedWithoutQuantity() + " completed collection(s) without a harvested quantity recorded by the team "
                            + "leader: harvested production is incomplete."), String.valueOf(collectes.completedWithoutQuantity()),
                    "/collection-supervision"));
        }

        for (PressoirStatsDTO pressoir : pressoirs.items()) {
            Double load = pressoir.loadPercent();
            if (load != null && load > loadThreshold) {
                insights.add(new InsightDTO("PRESSOIR_HIGH_LOAD", InsightSeverity.CRITICAL, tr("Pressoir très sollicité", "Heavily loaded mill"),
                        tr(pressoir.name() + " a reçu " + fr2(pressoir.receivedTonnes()) + " t pour une capacité de "
                                + fr2(pressoir.capacityTonnes()) + " t sur la période.",
                           pressoir.name() + " received " + fr2(pressoir.receivedTonnes()) + " t for a capacity of "
                                + fr2(pressoir.capacityTonnes()) + " t over the period."), pct(load), "/mill"));
            }
        }
        if (pressoirs.items().size() > 1) {
            pressoirs.items().stream().filter(p -> p.id().equals(pressoirs.mostAvailableId())).findFirst()
                    .ifPresent(p -> insights.add(new InsightDTO("PRESSOIR_MOST_AVAILABLE", InsightSeverity.INFO,
                            tr("Plus grande capacité disponible", "Largest available capacity"),
                            tr(p.name() + " déclare la plus grande capacité disponible"
                                    + (p.capacityUpdatedAt() != null ? " (mise à jour le " + day(p.capacityUpdatedAt()) + ")" : "") + ".",
                               p.name() + " declares the largest available capacity"
                                    + (p.capacityUpdatedAt() != null ? " (updated on " + day(p.capacityUpdatedAt()) + ")" : "") + "."),
                            fr2(p.availableTonnes()) + " t", "/pressoirs")));
        }

        if (quality.goodSharePercent() != null && quality.previousGoodSharePercent() != null) {
            double delta = round1(quality.goodSharePercent() - quality.previousGoodSharePercent());
            if (Math.abs(delta) >= QUALITY_CHANGE_POINTS) {
                boolean better = delta > 0;
                insights.add(new InsightDTO(better ? "QUALITY_UP" : "QUALITY_DOWN",
                        better ? InsightSeverity.SUCCESS : InsightSeverity.WARNING,
                        better ? tr("Qualité en amélioration", "Quality improving") : tr("Qualité en recul", "Quality declining"),
                        tr("La part (en poids) des réceptions de qualité excellente ou bonne passe de "
                                + fr1(quality.previousGoodSharePercent()) + " % à " + fr1(quality.goodSharePercent()) + " %.",
                           "The share (by weight) of excellent or good receipts goes from "
                                + fr1(quality.previousGoodSharePercent()) + "% to " + fr1(quality.goodSharePercent()) + "%."),
                        signed(delta) + " pts", "/mill"));
            }
        }

        List<ReceiptByMillDay> refused = receipts.stream().filter(r -> !isReceived(r)).toList();
        if (!refused.isEmpty()) {
            String refusedT = fr2(tonnes(refused.stream().mapToDouble(ReceiptByMillDay::getWeightKg).sum()));
            insights.add(new InsightDTO("RECEIPTS_REFUSED", InsightSeverity.WARNING, tr("Réceptions refusées", "Refused receipts"),
                    tr(refused.size() + (refused.size() > 1 ? " réceptions ont été refusées" : " réception a été refusée")
                            + " au pressoir (" + refusedT + " t).",
                       refused.size() + (refused.size() > 1 ? " receipts were refused" : " receipt was refused")
                            + " at the mill (" + refusedT + " t)."),
                    String.valueOf(refused.size()), "/pressoirs"));
        }
        return insights;
    }

    /* ---------- Outils ---------- */

    static String qualityLabel(ReceiptQuality quality) {
        return switch (quality) {
            case EXCELLENT -> tr("Excellente", "Excellent");
            case GOOD -> tr("Bonne", "Good");
            case AVERAGE -> tr("Moyenne", "Average");
            case POOR -> tr("Faible", "Poor");
        };
    }

    /** « 12,5 % » en français, « 12.5% » en anglais. */
    static String pct(double value) {
        return fr1(value) + pctSuffix();
    }

    static String pctSuffix() {
        return oliveconnectBE.config.Lang.en() ? "%" : " %";
    }

    static long countStatus(List<Tour> tours, TourStatus status) {
        return tours.stream().filter(t -> t.getStatus() == status).count();
    }

    static Set<UUID> activeOrchards(List<Tour> tours) {
        Set<UUID> ids = new HashSet<>();
        tours.forEach(t -> stops(t).forEach(stop -> { if (stop.getOrchardId() != null) ids.add(stop.getOrchardId()); }));
        return ids;
    }

    static List<TourStop> stops(Tour tour) {
        return tour.getStops() == null ? List.of() : tour.getStops();
    }

    /**
     * Jour réel de l'opération : la date planifiée, sauf pour une tournée démarrée ou terminée avant celle-ci — le
     * démarrage, les saisies et la clôture mettent à jour {@code updated_at}, qui date alors l'opération.
     */
    static LocalDate day(Tour tour) {
        LocalDate scheduled = scheduledDay(tour);
        boolean operated = tour.getStatus() == TourStatus.IN_PROGRESS || tour.getStatus() == TourStatus.COMPLETED;
        if (operated && tour.getUpdatedAt() != null) {
            LocalDate updated = tour.getUpdatedAt().atZone(ResourceTime.ZONE).toLocalDate();
            if (updated.isBefore(scheduled)) return updated;
        }
        return scheduled;
    }

    /** Date planifiée de la tournée (retards). */
    static LocalDate scheduledDay(Tour tour) {
        return tour.getScheduledDate().atZone(ResourceTime.ZONE).toLocalDate();
    }

    private static String day(Instant instant) {
        LocalDate date = instant.atZone(ResourceTime.ZONE).toLocalDate();
        return oliveconnectBE.config.Lang.en()
                ? String.format("%02d/%02d/%d", date.getMonthValue(), date.getDayOfMonth(), date.getYear())
                : String.format(Locale.FRANCE, "%02d/%02d/%d", date.getDayOfMonth(), date.getMonthValue(), date.getYear());
    }

    /** Éléments dont le jour est dans [bucket[0], bucket[1]). */
    static List<Tour> inTours(List<Tour> tours, LocalDate[] bucket) {
        return tours.stream().filter(t -> within(day(t), bucket)).toList();
    }

    static List<ReceiptByMillDay> inReceipts(List<ReceiptByMillDay> receipts, LocalDate[] bucket) {
        return receipts.stream().filter(r -> within(r.getKey().getReceiptDay(), bucket)).toList();
    }

    private static boolean within(LocalDate day, LocalDate[] bucket) {
        return !day.isBefore(bucket[0]) && day.isBefore(bucket[1]);
    }

    private static Instant max(Instant a, Instant b) {
        if (a == null) return b;
        if (b == null) return a;
        return b.isAfter(a) ? b : a;
    }

    static long days(LocalDate from, LocalDate to) {
        return ChronoUnit.DAYS.between(from, to) + 1;
    }

    static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    static double tonnes(double kg) {
        return Math.round(kg / 10.0) / 100.0;
    }

    /** Conversion en tonnes qui conserve « non renseigné ». */
    static Double tonnes(Double kg) {
        return kg == null ? null : tonnes(kg.doubleValue());
    }

    static double percent(double part, double total) {
        return total > 0 ? round1(part / total * 100) : 0;
    }

    static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    static String fr1(double value) {
        return String.format(oliveconnectBE.config.Lang.numberLocale(), "%.1f", value);
    }

    static String fr2(double value) {
        return String.format(oliveconnectBE.config.Lang.numberLocale(), "%.2f", value);
    }

    static String signed(double value) {
        return (value > 0 ? "+" : value < 0 ? "−" : "") + fr1(Math.abs(value));
    }
}
