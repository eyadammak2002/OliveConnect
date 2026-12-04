package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourByTeamLeaderRepository;
import oliveconnectBE.dto.AdminStatsDtos.ActivityPointDTO;
import oliveconnectBE.dto.AdminStatsDtos.AdminStatsResponse;
import oliveconnectBE.dto.AdminStatsDtos.CollectesDTO;
import oliveconnectBE.dto.AdminStatsDtos.InsightDTO;
import oliveconnectBE.dto.AdminStatsDtos.InsightSeverity;
import oliveconnectBE.dto.AdminStatsDtos.KpiDTO;
import oliveconnectBE.dto.AdminStatsDtos.KpisDTO;
import oliveconnectBE.dto.AdminStatsDtos.MillOptionDTO;
import oliveconnectBE.dto.AdminStatsDtos.OrchardsDTO;
import oliveconnectBE.dto.AdminStatsDtos.PressoirStatsDTO;
import oliveconnectBE.dto.AdminStatsDtos.PressoirsDTO;
import oliveconnectBE.dto.AdminStatsDtos.QualityDTO;
import oliveconnectBE.dto.AdminStatsDtos.QualityPointDTO;
import oliveconnectBE.dto.AdminStatsDtos.StatsFiltersDTO;
import oliveconnectBE.dto.AdminStatsDtos.StatsPeriodDTO;
import oliveconnectBE.dto.UserStatsDtos.KpiCardDTO;
import oliveconnectBE.dto.UserStatsDtos.KpiUnit;
import oliveconnectBE.dto.UserStatsDtos.ReceiptItemDTO;
import oliveconnectBE.dto.UserStatsDtos.ReceiptsDTO;
import oliveconnectBE.dto.UserStatsDtos.RequestBucketDTO;
import oliveconnectBE.dto.UserStatsDtos.RequestItemDTO;
import oliveconnectBE.dto.UserStatsDtos.RequestStatusCountDTO;
import oliveconnectBE.dto.UserStatsDtos.RequestsDTO;
import oliveconnectBE.dto.UserStatsDtos.ResourceCategoryStatsDTO;
import oliveconnectBE.dto.UserStatsDtos.ResourceUsageDTO;
import oliveconnectBE.dto.UserStatsDtos.ResourcesDTO;
import oliveconnectBE.dto.UserStatsDtos.ScopeDTO;
import oliveconnectBE.dto.UserStatsDtos.UserStatsResponse;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.OrchardStatus;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.exception.InvalidStatsQueryException;
import oliveconnectBE.mapper.EquipmentMapper;
import oliveconnectBE.service.interfaces.UserStatsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static oliveconnectBE.config.Lang.tr;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.active;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.day;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.days;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.fr1;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.fr2;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.isReceived;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.kpi;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.percent;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.round1;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.signed;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.stops;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.tonnes;
import static oliveconnectBE.service.impl.AdminStatsServiceImpl.variation;

/**
 * Statistiques du compte connecté. Chaque rôle reçoit les agrégats de {@link AdminStatsServiceImpl}
 * calculés sur ses seules données, plus les sections propres à son métier :
 * <ul>
 *   <li><b>ADMIN</b> : statistiques globales (service administrateur inchangé) ;</li>
 *   <li><b>COLLECTION_MANAGER</b> : collectes, vergers, pressoirs (lecture autorisée) et file des demandes ;</li>
 *   <li><b>TEAM_LEADER</b> : ses tournées uniquement (partition tours_by_team_leader) ;</li>
 *   <li><b>FARMER</b> : ses vergers, ses demandes et les seules étapes de ses vergers dans les collectes. Les
 *       quantités collectées et réceptionnées, déclarées par collecte (plusieurs agriculteurs), ne lui sont pas
 *       attribuables et ne sont pas exposées, pas plus que les chefs d'équipe ou les pressoirs ;</li>
 *   <li><b>MILL_MANAGER</b> : pressoirs, réceptions et qualité ;</li>
 *   <li><b>LOGISTICS_MANAGER</b> : ressources logistiques et collectes qui les mobilisent.</li>
 * </ul>
 */
@Service
public class UserStatsServiceImpl implements UserStatsService {

    static final int MAX_LIST_ITEMS = 200;
    /** Rôles autorisés à consulter les pressoirs (ResourceRoles.MILL_READ) : seuls à pouvoir filtrer par pressoir. */
    static final Set<Role> MILL_READERS = EnumSet.of(Role.ADMIN, Role.COLLECTION_MANAGER, Role.MILL_MANAGER);
    static final List<ResourceCategory> LOGISTIC_CATEGORIES =
            List.of(ResourceCategory.TRACTOR, ResourceCategory.BENNE, ResourceCategory.WORKER, ResourceCategory.EQUIPMENT);
    /** Libellé d'une catégorie de ressources dans la langue de la requête. */
    static String categoryLabel(ResourceCategory category) {
        return switch (category) {
            case TRACTOR -> tr("Tracteurs", "Tractors");
            case BENNE -> tr("Bennes", "Trailers");
            case WORKER -> tr("Ouvriers", "Workers");
            case EQUIPMENT -> tr("Matériel", "Equipment");
            case PRESSOIR -> tr("Pressoirs", "Mills");
        };
    }

    /** Libellé d'un statut de demande dans la langue de la requête. */
    static String requestLabel(HarvestRequestStatus status) {
        return switch (status) {
            case PENDING -> tr("En attente", "Pending");
            case APPROVED -> tr("Acceptées, à planifier", "Accepted, to schedule");
            case SCHEDULED -> tr("Planifiées", "Scheduled");
            case COMPLETED -> tr("Récoltes réalisées", "Harvests completed");
            case CANCELLED -> tr("Annulées ou refusées", "Cancelled or rejected");
        };
    }

    static final String S_ACTIVITY = "activity";
    static final String S_ORCHARDS = "orchards";
    static final String S_COLLECTES = "collectes";
    static final String S_QUALITY = "quality";
    static final String S_QUALITY_TREND = "qualityTrend";
    static final String S_PRESSOIRS = "pressoirs";
    static final String S_REQUESTS = "requests";
    static final String S_RESOURCES = "resources";
    static final String S_RECEIPTS = "receipts";
    static final String S_INSIGHTS = "insights";
    static final String S_RANKING = "orchardRanking";

    /** Quantité récoltée (terrain), quantité réceptionnée (pressoir) et collectes terminées : jamais de « collecté ». */
    static final List<String> ALL_SERIES = List.of("harvested", "received", "completed");
    private static final List<String> ADMIN_SECTIONS = List.of(S_ACTIVITY, S_ORCHARDS, S_REQUESTS, S_COLLECTES, S_QUALITY,
            S_PRESSOIRS, S_QUALITY_TREND, S_INSIGHTS, S_RANKING);
    private static final Set<String> FIELD_INSIGHTS = Set.of("PRODUCTION_UP", "PRODUCTION_DOWN", "PRODUCTION_STABLE",
            "TOP_ORCHARD", "COLLECTES_COMPLETION", "COLLECTES_OVERDUE", "HARVEST_QUANTITY_MISSING");

    static String harvestHint() {
        return tr("Quantités enregistrées sur le terrain par les chefs d’équipe après la récolte (saisies par verger, ou total "
                + "déclaré à la clôture d’une collecte sans saisie par verger). Les demandes acceptées ou planifiées et les "
                + "réceptions au pressoir ne sont pas comptées.",
                "Quantities recorded in the field by team leaders after harvesting (per-orchard entries, or the total declared "
                + "when closing a collection without per-orchard entries). Accepted or scheduled requests and mill receipts are not counted.");
    }

    static String receivedHint() {
        return tr("Poids des olives effectivement reçues au pressoir (réceptions non refusées), enregistré par le responsable "
                + "du pressoir. Distinct de la quantité récoltée.",
                "Weight of olives actually received at the mill (non-refused receipts), recorded by the mill manager. "
                + "Distinct from the harvested quantity.");
    }

    static String collectesHint() {
        return tr("Collectes (tournées de récolte) au statut « terminée », sur les collectes non annulées de la période. Une "
                + "demande acceptée ou planifiée n’en fait pas partie.",
                "Collections (harvest tours) with « completed » status, out of the period’s non-cancelled collections. "
                + "An accepted or scheduled request is not included.");
    }

    private final AdminStatsServiceImpl admin;
    private final TourByTeamLeaderRepository teamLeaderTours;
    private final HarvestRequestRepository requestRepository;
    private final HarvestRequestQueueRepository queueRepository;
    private final MillRepository millRepository;
    private final OrchardRepository orchardRepository;
    private final ResourceStore resourceStore;
    private final EquipmentMapper equipmentMapper;
    private final double changeThreshold;

    public UserStatsServiceImpl(AdminStatsServiceImpl admin, TourByTeamLeaderRepository teamLeaderTours,
                                HarvestRequestRepository requestRepository, HarvestRequestQueueRepository queueRepository,
                                MillRepository millRepository, OrchardRepository orchardRepository,
                                ResourceStore resourceStore, EquipmentMapper equipmentMapper,
                                @Value("${app.stats.production-change-threshold:15}") double changeThreshold) {
        this.admin = admin;
        this.teamLeaderTours = teamLeaderTours;
        this.requestRepository = requestRepository;
        this.queueRepository = queueRepository;
        this.millRepository = millRepository;
        this.orchardRepository = orchardRepository;
        this.resourceStore = resourceStore;
        this.equipmentMapper = equipmentMapper;
        this.changeThreshold = changeThreshold;
    }

    @Override
    public UserStatsResponse stats(UUID userId, Role role, String period, String from, String to, String granularity,
                                   UUID millId) {
        return stats(userId, role, period, from, to, granularity, millId, LocalDate.now(ResourceTime.ZONE));
    }

    UserStatsResponse stats(UUID userId, Role role, String period, String from, String to, String granularity,
                            UUID millId, LocalDate today) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(role, "role");
        if (millId != null && !MILL_READERS.contains(role)) {
            throw new InvalidStatsQueryException(tr("Le filtre par pressoir n'est pas disponible pour votre profil.", "The mill filter is not available for your profile."));
        }
        return switch (role) {
            case ADMIN -> forAdmin(admin.stats(period, from, to, granularity, millId, today), today);
            case COLLECTION_MANAGER -> collectionManager(admin.stats(period, from, to, granularity, millId, today), today);
            case FARMER -> farmer(userId, context(admin.resolvePeriod(period, from, to, granularity, today), today));
            case TEAM_LEADER -> teamLeader(userId, context(admin.resolvePeriod(period, from, to, granularity, today), today));
            case MILL_MANAGER -> millManager(context(admin.resolvePeriod(period, from, to, granularity, today), today), millId);
            case LOGISTICS_MANAGER -> logistics(context(admin.resolvePeriod(period, from, to, granularity, today), today));
        };
    }

    /** Période résolue, intervalles de la granularité et date du jour. */
    record Ctx(StatsPeriodDTO range, LocalDate today, List<LocalDate[]> buckets, List<LocalDate[]> previousBuckets,
               long days, long previousDays) {
    }

    private static Ctx context(StatsPeriodDTO range, LocalDate today) {
        return new Ctx(range, today,
                HarvestMonitoringServiceImpl.buckets(range.from(), range.to(), range.granularity()),
                HarvestMonitoringServiceImpl.buckets(range.previousFrom(), range.previousTo(), range.granularity()),
                days(range.from(), range.to()), days(range.previousFrom(), range.previousTo()));
    }

    /* =================================================================== */
    /* ADMIN : statistiques globales                                         */
    /* =================================================================== */

    UserStatsResponse forAdmin(AdminStatsResponse r, LocalDate today) {
        Ctx c = context(r.period(), today);
        RequestsDTO requests = requests(queueRows(c.range().from(), c.range().to()),
                queueRows(c.range().previousFrom(), c.range().previousTo()), c, true);
        List<KpiCardDTO> cards = new ArrayList<>();
        cards.add(requestsCard(requests, c, tr("Demandes de récolte", "Harvest requests"),
                tr("Demandes déposées par les agriculteurs sur la période. Une demande acceptée n'est pas une récolte réalisée.", "Requests submitted by farmers over the period. An accepted request is not a completed harvest."),
                requestsSub(requests)));
        cards.addAll(adminCards(r));
        List<InsightDTO> insights = new ArrayList<>(r.insights());
        insights.addAll(requestInsights(requests, true));
        ScopeDTO scope = new ScopeDTO(Role.ADMIN, tr("Administrateur", "Administrator"),
                tr("Pilotez la performance de votre coopérative grâce aux données et aux analyses.", "Steer your cooperative’s performance with data and analytics."),
                tr("Toute la coopérative", "The whole cooperative"), ADMIN_SECTIONS,
                links("collectes", "/collection-supervision", "pressoirs", "/pressoirs", "orchards", "/orchard-map",
                        "harvests", "/harvest-monitoring"));
        return new UserStatsResponse(scope, r.period(), r.filters(), cards, ALL_SERIES, r.activity(),
                r.orchards(), r.collectes(), r.quality(), r.pressoirs(), requests, null, null, insights);
    }

    private static List<KpiCardDTO> adminCards(AdminStatsResponse r) {
        KpisDTO k = r.kpis();
        long receipts = r.pressoirs().items().stream().mapToLong(PressoirStatsDTO::receipts).sum();
        return new ArrayList<>(List.of(
                card("harvested", tr("Quantité récoltée", "Harvested quantity"), harvestHint(), KpiUnit.TONNES, k.harvested(), withHarvest(r.orchards())),
                card("received", tr("Quantité réceptionnée", "Received quantity"), receivedHint(),
                        KpiUnit.TONNES, k.received(), receipts > 0 ? plural(receipts, "réception", "réceptions") : null),
                card("collectes", tr("Collectes terminées", "Completed collections"), collectesHint(), KpiUnit.COUNT, k.collectes(), completionSub(r.collectes())),
                card("orchards", tr("Vergers actifs", "Active orchards"),
                        tr("Vergers ayant au moins une collecte non annulée sur la période, sur le total des vergers enregistrés.", "Orchards with at least one non-cancelled collection over the period, out of all registered orchards."),
                        KpiUnit.COUNT, k.orchards(), null)));
    }

    /* =================================================================== */
    /* RESPONSABLE DE COLLECTE : collectes, vergers, pressoirs, demandes     */
    /* =================================================================== */

    private UserStatsResponse collectionManager(AdminStatsResponse r, LocalDate today) {
        Ctx c = context(r.period(), today);
        List<RequestRow> rows = queueRows(c.range().from(), c.range().to());
        List<RequestRow> previousRows = queueRows(c.range().previousFrom(), c.range().previousTo());
        RequestsDTO requests = requests(rows, previousRows, c, true);

        List<KpiCardDTO> cards = new ArrayList<>();
        cards.add(requestsCard(requests, c, tr("Demandes reçues", "Requests received"),
                tr("Demandes déposées par les agriculteurs sur la période. Une demande acceptée n'est pas une récolte réalisée.", "Requests submitted by farmers over the period. An accepted request is not a completed harvest."),
                requestsSub(requests)));
        cards.addAll(adminCards(r));

        Map<String, String> rewrite = links("/harvest-monitoring", "/tours", "/collection-supervision", "/tours",
                "/orchard-map", "/orchard-map", "/mill", "/mill", "/pressoirs", "/pressoirs");
        List<InsightDTO> insights = new ArrayList<>(scoped(r.insights(), null, rewrite));
        insights.addAll(requestInsights(requests, true));

        List<String> sections = new ArrayList<>(ADMIN_SECTIONS);
        ScopeDTO scope = new ScopeDTO(Role.COLLECTION_MANAGER, tr("Responsable de collecte", "Collection manager"),
                tr("Suivez vos demandes de récolte, vos collectes et l’acheminement vers les pressoirs.", "Track your harvest requests, collections and deliveries to the mills."),
                tr("Collectes, demandes de récolte et pressoirs de la coopérative", "The cooperative’s collections, harvest requests and mills"), sections,
                links("collectes", "/tours", "pressoirs", "/pressoirs", "orchards", "/orchard-map", "harvests", "/tours",
                        "requests", "/harvest-requests"));
        return new UserStatsResponse(scope, r.period(), r.filters(), cards, ALL_SERIES, r.activity(), r.orchards(),
                r.collectes(), r.quality(), r.pressoirs(), requests, null, null, insights);
    }

    private List<RequestRow> queueRows(LocalDate first, LocalDate last) {
        return queueRepository.findByScopeBetween("ALL", startOf(first), startOf(last.plusDays(1))).stream()
                .filter(q -> q.getKey() != null && q.getKey().getCreatedAt() != null)
                .map(UserStatsServiceImpl::row)
                .toList();
    }

    /* =================================================================== */
    /* AGRICULTEUR : ses vergers, ses demandes, ses étapes de collecte       */
    /* =================================================================== */

    private UserStatsResponse farmer(UUID farmerId, Ctx c) {
        StatsPeriodDTO range = c.range();
        List<Orchard> orchards = orchardRepository.findByFarmerId(farmerId);
        Set<UUID> own = orchards.stream().map(o -> o.getKey().getId()).collect(Collectors.toSet());

        List<Tour> allTours = trimToOrchards(admin.loadTours(range.from(), range.to()), own);
        List<Tour> previousAll = trimToOrchards(admin.loadTours(range.previousFrom(), range.previousTo()), own);
        List<Tour> tours = active(allTours);
        List<Tour> previousTours = active(previousAll);

        KpisDTO k = admin.kpis(tours, previousTours, List.of(), List.of(), orchards.size(), c.buckets());
        OrchardsDTO orchardStats = admin.orchards(tours, previousTours, orchards);
        CollectesDTO collectes = admin.collectes(allTours, previousTours, c.buckets(), c.today());
        List<ActivityPointDTO> activity = admin.activity(tours, previousTours, List.of(), List.of(), c.buckets(), c.previousBuckets());

        List<HarvestRequest> mine = requestRepository.findByFarmerId(farmerId);
        List<RequestRow> rows = farmerRows(mine, range.from(), range.to());
        List<RequestRow> previousRows = farmerRows(mine, range.previousFrom(), range.previousTo());
        RequestsDTO requests = requests(rows, previousRows, c, false);

        List<KpiCardDTO> cards = List.of(
                card("harvested", tr("Ma quantité récoltée", "My harvested quantity"),
                        tr("Quantités enregistrées sur vos vergers par le chef d’équipe après la récolte. Une demande acceptée ou planifiée n’est pas comptée.", "Quantities recorded on your orchards by the team leader after harvesting. An accepted or scheduled request is not counted."),
                        KpiUnit.TONNES, k.harvested(), withHarvest(orchardStats)),
                requestsCard(requests, c, tr("Demandes de récolte", "Harvest requests"), tr("Demandes que vous avez déposées sur la période.", "Requests you submitted over the period."),
                        requestsSub(requests)),
                card("collectes", tr("Collectes terminées", "Completed collections"),
                        tr("Collectes de vos vergers terminées, sur les collectes non annulées de la période. Une demande acceptée ou planifiée n’en fait pas partie.", "Completed collections of your orchards, out of the period’s non-cancelled collections. An accepted or scheduled request is not included."),
                        KpiUnit.COUNT, k.collectes(), operationsSub(collectes)),
                activeOrchardsCard(orchards, k.orchards()));

        List<InsightDTO> insights = new ArrayList<>(scoped(
                admin.insights(k, orchardStats, emptyPressoirs(), admin.quality(List.of(), List.of(), c.buckets()), collectes, List.of()),
                Set.of("PRODUCTION_UP", "PRODUCTION_DOWN", "PRODUCTION_STABLE", "TOP_ORCHARD", "ORCHARDS_INACTIVE",
                        "COLLECTES_COMPLETION", "COLLECTES_OVERDUE", "HARVEST_QUANTITY_MISSING"),
                links("/harvest-monitoring", "/orchards", "/orchard-map", "/orchards", "/collection-supervision", "/harvest-requests")));
        insights.addAll(requestInsights(requests, false));

        ScopeDTO scope = new ScopeDTO(Role.FARMER, tr("Agriculteur", "Farmer"),
                tr("Suivez la production de vos vergers, vos demandes de récolte et vos collectes.", "Track your orchards’ production, harvest requests and collections."),
                orchards.isEmpty() ? tr("Aucun verger enregistré", "No registered orchard") : plural(orchards.size(), tr("verger", "orchard"), tr("vergers", "orchards")) + tr(" de votre exploitation", " on your farm"),
                List.of(S_ACTIVITY, S_ORCHARDS, S_COLLECTES, S_REQUESTS, S_INSIGHTS, S_RANKING),
                links("orchards", "/orchards", "harvests", "/orchards", "collectes", "/harvest-requests",
                        "requests", "/harvest-requests", "map", "/orchard-map"));
        StatsPeriodDTO resolved = resolved(range, AdminStatsServiceImpl.dataUpdatedAt(allTours, List.of()),
                rows.stream().map(RequestRow::updatedAt).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null));
        return new UserStatsResponse(scope, resolved, null, cards, List.of("harvested", "completed"), activity,
                orchardStats, collectes, null, null, requests, null, null, insights);
    }

    /**
     * Vergers actifs selon leur statut enregistré (actif ou en récolte), sur les vergers de l'agriculteur (état
     * actuel) ; le nombre de vergers ayant eu une collecte sur la période est indiqué en complément.
     */
    private static KpiCardDTO activeOrchardsCard(List<Orchard> orchards, KpiDTO visited) {
        long active = orchards.stream()
                .filter(o -> o.getOrchardStatus() == OrchardStatus.ACTIVE || o.getOrchardStatus() == OrchardStatus.HARVESTING).count();
        long harvesting = orchards.stream().filter(o -> o.getOrchardStatus() == OrchardStatus.HARVESTING).count();
        List<String> parts = new ArrayList<>();
        if (harvesting > 0) parts.add(harvesting + tr(" en récolte", " harvesting"));
        long withCollecte = visited.value() == null ? 0 : visited.value().longValue();
        parts.add(withCollecte + tr(" avec collecte sur la période", " with a collection in the period"));
        return new KpiCardDTO("orchards", tr("Vergers actifs", "Active orchards"),
                tr("Vos vergers au statut « actif » ou « en récolte » (état actuel), sur vos vergers enregistrés.",
                        "Your orchards with « active » or « harvesting » status (current state), out of your registered orchards."),
                KpiUnit.COUNT, (double) active, (double) orchards.size(), null, null, List.of(), null,
                String.join(" · ", parts), null, true);
    }

    /**
     * Collectes contenant au moins un verger de l'agriculteur, réduites à ses étapes. Le chef d'équipe, le pressoir
     * et les ressources concernent toute la collecte : ils sont retirés. Le total déclaré à la clôture n'est conservé
     * que si toutes les étapes sont des vergers de l'agriculteur (il lui est alors entièrement attribuable).
     */
    static List<Tour> trimToOrchards(List<Tour> tours, Set<UUID> own) {
        List<Tour> trimmed = new ArrayList<>();
        for (Tour tour : tours) {
            List<TourStop> mine = stops(tour).stream()
                    .filter(stop -> stop.getOrchardId() != null && own.contains(stop.getOrchardId())).toList();
            if (mine.isEmpty()) continue;
            Tour copy = new Tour();
            copy.setId(tour.getId());
            copy.setScheduledDate(tour.getScheduledDate());
            copy.setStatus(tour.getStatus());
            copy.setCreatedAt(tour.getCreatedAt());
            copy.setUpdatedAt(tour.getUpdatedAt());
            if (mine.size() == stops(tour).size()) copy.setHarvestedQuantityKg(tour.getHarvestedQuantityKg());
            copy.setStops(new ArrayList<>(mine));
            trimmed.add(copy);
        }
        return trimmed;
    }

    private static List<RequestRow> farmerRows(List<HarvestRequest> requests, LocalDate first, LocalDate last) {
        return requests.stream()
                .filter(r -> r.getCreatedAt() != null && within(localDay(r.getCreatedAt()), first, last))
                .map(UserStatsServiceImpl::row)
                .toList();
    }

    /* =================================================================== */
    /* CHEF D'ÉQUIPE : ses tournées                                          */
    /* =================================================================== */

    private UserStatsResponse teamLeader(UUID teamLeaderId, Ctx c) {
        StatsPeriodDTO range = c.range();
        List<Tour> allTours = teamLeaderTours(teamLeaderId, range.from(), range.to());
        List<Tour> previousAll = teamLeaderTours(teamLeaderId, range.previousFrom(), range.previousTo());
        List<Tour> tours = active(allTours);
        List<Tour> previousTours = active(previousAll);

        // Vergers visités sur les deux périodes (noms et régions enregistrés).
        Set<UUID> visited = new HashSet<>(AdminStatsServiceImpl.activeOrchards(tours));
        visited.addAll(AdminStatsServiceImpl.activeOrchards(previousTours));
        List<Orchard> orchards = new ArrayList<>();
        if (!visited.isEmpty()) {
            orchardRepository.findAll().forEach(o -> { if (visited.contains(o.getKey().getId())) orchards.add(o); });
        }
        int perimeter = Math.max(orchards.size(), visited.size());

        KpisDTO k = admin.kpis(tours, previousTours, List.of(), List.of(), perimeter, c.buckets());
        OrchardsDTO orchardStats = admin.orchards(tours, previousTours, orchards);
        orchardStats = new OrchardsDTO(orchardStats.totalTonnes(), perimeter, orchardStats.activeOrchards(),
                orchardStats.orchardsWithHarvest(), orchardStats.ranking());
        CollectesDTO collectes = admin.collectes(allTours, previousTours, c.buckets(), c.today());
        List<ActivityPointDTO> activity = admin.activity(tours, previousTours, List.of(), List.of(), c.buckets(), c.previousBuckets());

        // Demandes de récolte attribuées (étapes des collectes non annulées) et ouvriers affectés à ces collectes.
        long assigned = assignedRequests(tours);
        long harvestedStops = harvestedStops(tours);
        KpiDTO requestsKpi = kpi((double) assigned, null, previousTours.isEmpty() ? null : (double) assignedRequests(previousTours),
                c.buckets().stream().map(b -> (double) assignedRequests(AdminStatsServiceImpl.inTours(tours, b))).toList(), null);
        long workers = workers(tours).size();
        KpiDTO workersKpi = kpi((double) workers, null, previousTours.isEmpty() ? null : (double) workers(previousTours).size(),
                c.buckets().stream().map(b -> (double) workers(AdminStatsServiceImpl.inTours(tours, b)).size()).toList(), null);

        List<KpiCardDTO> cards = List.of(
                card("harvested", tr("Quantité récoltée", "Harvested quantity"),
                        tr("Quantités que vous avez enregistrées après la récolte (saisies par verger, ou total déclaré à la clôture).", "Quantities you recorded after harvesting (per-orchard entries, or the total declared at closing)."),
                        KpiUnit.TONNES, k.harvested(), withHarvest(orchardStats)),
                card("requests", tr("Demandes attribuées", "Assigned requests"),
                        tr("Demandes de récolte acceptées et affectées à vos collectes non annulées de la période (une étape = une demande).",
                                "Accepted harvest requests assigned to your non-cancelled collections over the period (one stop = one request)."),
                        KpiUnit.COUNT, requestsKpi,
                        assigned > 0 ? harvestedStops + tr(" récoltée(s)", " harvested") + " · " + (assigned - harvestedStops) + tr(" à récolter", " to harvest") : null),
                card("collectes", tr("Collectes terminées", "Completed collections"),
                        tr("Vos collectes terminées, sur vos collectes non annulées de la période.", "Your completed collections, out of your non-cancelled collections over the period."),
                        KpiUnit.COUNT, k.collectes(), operationsSub(collectes)),
                card("workers", tr("Ouvriers mobilisés", "Workers assigned"),
                        tr("Ouvriers distincts affectés à vos collectes non annulées de la période.", "Distinct workers assigned to your non-cancelled collections over the period."),
                        KpiUnit.COUNT, workersKpi, null),
                card("orchards", tr("Vergers visités", "Orchards visited"),
                        tr("Vergers de vos collectes non annulées de la période, sur les vergers visités sur la période et la période de comparaison.", "Orchards of your non-cancelled collections over the period, out of the orchards visited in the period and the comparison period."),
                        KpiUnit.COUNT, k.orchards(), null));

        List<InsightDTO> insights = scoped(
                admin.insights(k, orchardStats, emptyPressoirs(), admin.quality(List.of(), List.of(), c.buckets()), collectes, List.of()),
                FIELD_INSIGHTS,
                links("/harvest-monitoring", "/team-leader/harvests", "/orchard-map", "/team-leader/orchards",
                        "/collection-supervision", "/team-leader/tours"));

        ScopeDTO scope = new ScopeDTO(Role.TEAM_LEADER, tr("Chef d’équipe", "Team leader"),
                tr("Mesurez l’avancement de vos collectes et les quantités récoltées par votre équipe.", "Measure your collections’ progress and the quantities harvested by your team."),
                tr("Vos collectes et les vergers visités", "Your collections and the orchards visited"), List.of(S_ACTIVITY, S_ORCHARDS, S_COLLECTES, S_INSIGHTS, S_RANKING),
                links("collectes", "/team-leader/tours", "harvests", "/team-leader/harvests", "orchards", "/team-leader/orchards"));
        return new UserStatsResponse(scope, resolved(range, AdminStatsServiceImpl.dataUpdatedAt(allTours, List.of()), null), null,
                cards, List.of("harvested", "completed"), activity, orchardStats, collectes, null, null,
                null, null, null, insights);
    }

    /** Tournées du chef d'équipe opérées dans [first, last] (même règle de date que {@code AdminStatsServiceImpl#loadTours}). */
    /** Demandes de récolte (étapes distinctes) des collectes. */
    static long assignedRequests(List<Tour> tours) {
        return tours.stream().flatMap(t -> stops(t).stream()).map(TourStop::getRequestId).filter(Objects::nonNull).distinct().count();
    }

    /** Étapes dont la récolte est terminée (saisie « terminée » par le chef d'équipe ou collecte clôturée). */
    static long harvestedStops(List<Tour> tours) {
        return tours.stream().flatMap(t -> stops(t).stream())
                .filter(s -> s.getRequestId() != null && s.getStatus() == HarvestRequestStatus.COMPLETED)
                .map(TourStop::getRequestId).distinct().count();
    }

    /** Ouvriers distincts affectés aux collectes. */
    static Set<UUID> workers(List<Tour> tours) {
        Set<UUID> ids = new HashSet<>();
        for (Tour tour : tours) {
            if (tour.getAssignedResources() == null) continue;
            for (ResourceSnapshot snapshot : tour.getAssignedResources()) {
                if (snapshot != null && snapshot.getResourceId() != null && snapshot.getCategory() == ResourceCategory.WORKER) {
                    ids.add(snapshot.getResourceId());
                }
            }
        }
        return ids;
    }

    /** Taux de réalisation et opérations encore ouvertes (en cours, planifiées). */
    private static String operationsSub(CollectesDTO collectes) {
        List<String> parts = new ArrayList<>();
        String rate = completionSub(collectes);
        if (rate != null) parts.add(rate);
        if (collectes.inProgress() > 0) parts.add(collectes.inProgress() + tr(" en cours", " in progress"));
        if (collectes.planned() > 0) parts.add(collectes.planned() + tr(" planifiée(s)", " planned"));
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    private List<Tour> teamLeaderTours(UUID teamLeaderId, LocalDate first, LocalDate last) {
        return AdminStatsServiceImpl.operatedWithin(teamLeaderTours.findByTeamLeaderBetween(teamLeaderId, startOf(first),
                        startOf(last.plusDays(1 + AdminStatsServiceImpl.EARLY_OPERATION_DAYS))).stream()
                .map(TourProjectionWriter::fromTeamLeader), first, last);
    }

    /* =================================================================== */
    /* RESPONSABLE DU PRESSOIR : réceptions, capacités, qualité              */
    /* =================================================================== */

    private UserStatsResponse millManager(Ctx c, UUID millId) {
        StatsPeriodDTO range = c.range();
        List<Mill> allMills = new ArrayList<>();
        millRepository.findAll().forEach(allMills::add);
        allMills.sort(Comparator.comparing(Mill::getName, Comparator.nullsLast(String::compareToIgnoreCase)));
        List<Mill> mills = allMills;
        if (millId != null) {
            mills = allMills.stream().filter(m -> millId.equals(m.getId())).toList();
            if (mills.isEmpty()) throw new InvalidStatsQueryException(tr("Pressoir inconnu.", "Unknown mill."));
        }
        Predicate<Tour> destined = millId == null ? t -> t.getPressoirId() != null : t -> millId.equals(t.getPressoirId());
        List<Tour> tours = active(admin.loadTours(range.from(), range.to()).stream().filter(destined).toList());
        List<Tour> previousTours = active(admin.loadTours(range.previousFrom(), range.previousTo()).stream().filter(destined).toList());
        List<ReceiptByMillDay> receipts = admin.loadReceipts(mills, range.from(), range.to());
        List<ReceiptByMillDay> previousReceipts = admin.loadReceipts(mills, range.previousFrom(), range.previousTo());

        KpisDTO k = admin.kpis(List.of(), List.of(), receipts, previousReceipts, 0, c.buckets());
        PressoirsDTO pressoirs = admin.pressoirs(mills, tours, receipts, c.days());
        PressoirsDTO previousPressoirs = admin.pressoirs(mills, previousTours, previousReceipts, c.previousDays());
        QualityDTO quality = admin.quality(receipts, previousReceipts, c.buckets());
        List<ActivityPointDTO> activity = admin.activity(List.of(), List.of(), receipts, previousReceipts, c.buckets(), c.previousBuckets());
        ReceiptsDTO receiptList = receipts(receipts, allMills);

        long refused = receiptList.refused();
        KpiDTO count = kpi((double) receipts.size(), null, previousReceipts.isEmpty() ? null : (double) previousReceipts.size(),
                c.buckets().stream().map(b -> (double) AdminStatsServiceImpl.inReceipts(receipts, b).size()).toList(), null);
        Double previousLoad = previousReceipts.isEmpty() ? null : previousPressoirs.averageLoadPercent();
        List<KpiCardDTO> cards = List.of(
                card("received", tr("Quantité réceptionnée", "Received quantity"), receivedHint(), KpiUnit.TONNES, k.received(), null),
                new KpiCardDTO("receipts", tr("Réceptions", "Receipts"), tr("Nombre de réceptions enregistrées sur la période, refusées comprises.", "Number of receipts recorded over the period, including refused ones."),
                        KpiUnit.COUNT, count.value(), null, count.previous(), count.variationPercent(), count.sparkline(),
                        null, refused > 0 ? plural(refused, tr("refusée", "refused"), tr("refusées", "refused")) : null, true, false),
                pointsCard("load", tr("Charge moyenne des pressoirs", "Average mill load"),
                        tr("Moyenne, sur les pressoirs, du poids reçu rapporté à la capacité de la période (capacité journalière × jours).", "Average across mills of the weight received relative to the period capacity (daily capacity × days)."),
                        pressoirs.averageLoadPercent(), previousLoad, List.of(),
                        tr("Capacité de la période : ", "Period capacity: ") + fr2(pressoirs.totalCapacityTonnes()) + " t", null),
                pointsCard("quality", tr("Qualité excellente ou bonne", "Excellent or good quality"),
                        tr("Part, en poids, des réceptions qualifiées de qualité excellente ou bonne.", "Share, by weight, of graded receipts rated excellent or good."),
                        quality.goodSharePercent(), quality.previousGoodSharePercent(),
                        quality.trend().stream().map(QualityPointDTO::goodSharePercent).toList(),
                        quality.averageAcidity() != null ? tr("Acidité moyenne ", "Average acidity ") + fr2(quality.averageAcidity()) + " %" : null, true));

        List<InsightDTO> insights = new ArrayList<>();
        trendInsight("RECEPTIONS", tr("Réceptions", "Receipts"), k.received(), tr("t réceptionnées", "t received"), "/mill").ifPresent(insights::add);
        insights.addAll(scoped(
                admin.insights(k, admin.orchards(List.of(), List.of(), List.of()), pressoirs, quality,
                        admin.collectes(List.of(), List.of(), c.buckets(), c.today()), receipts),
                Set.of("PRESSOIR_HIGH_LOAD", "PRESSOIR_MOST_AVAILABLE", "QUALITY_UP", "QUALITY_DOWN", "RECEIPTS_REFUSED"),
                links("/mill", "/mill", "/pressoirs", "/pressoirs")));

        ScopeDTO scope = new ScopeDTO(Role.MILL_MANAGER, tr("Responsable du pressoir", "Mill manager"),
                tr("Suivez les réceptions, la charge des pressoirs et la qualité des olives reçues.", "Track receipts, mill load and the quality of olives received."),
                millId == null ? tr("Tous les pressoirs", "All mills") : mills.get(0).getName(),
                List.of(S_ACTIVITY, S_PRESSOIRS, S_QUALITY, S_QUALITY_TREND, S_RECEIPTS, S_INSIGHTS),
                links("pressoirs", "/pressoirs", "receipts", "/mill"));
        return new UserStatsResponse(scope, resolved(range, AdminStatsServiceImpl.dataUpdatedAt(List.of(), receipts), null),
                new StatsFiltersDTO(millId, allMills.stream().map(m -> new MillOptionDTO(m.getId(), m.getName(), m.isActive())).toList()),
                cards, List.of("received"), activity, null, null, quality, pressoirs, null, null, receiptList, insights);
    }

    private static ReceiptsDTO receipts(List<ReceiptByMillDay> receipts, List<Mill> mills) {
        Map<UUID, String> names = new HashMap<>();
        mills.forEach(m -> names.put(m.getId(), m.getName()));
        List<ReceiptByMillDay> refused = receipts.stream().filter(r -> !isReceived(r)).toList();
        List<ReceiptItemDTO> items = receipts.stream()
                .sorted(Comparator.comparing((ReceiptByMillDay r) -> r.getKey().getReceivedAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(MAX_LIST_ITEMS)
                .map(r -> new ReceiptItemDTO(r.getKey().getReceiptId(), r.getKey().getReceivedAt(), r.getKey().getMillId(),
                        names.get(r.getKey().getMillId()), r.getBenneReference(), tonnes(r.getWeightKg()), r.getQuality(),
                        r.getAcidityPercent(), r.effectiveStatus()))
                .toList();
        return new ReceiptsDTO(receipts.size(), refused.size(),
                tonnes(refused.stream().mapToDouble(ReceiptByMillDay::getWeightKg).sum()), items);
    }

    /* =================================================================== */
    /* RESPONSABLE LOGISTIQUE : ressources et collectes                      */
    /* =================================================================== */

    private UserStatsResponse logistics(Ctx c) {
        StatsPeriodDTO range = c.range();
        List<Tour> allTours = admin.loadTours(range.from(), range.to());
        List<Tour> previousAll = admin.loadTours(range.previousFrom(), range.previousTo());
        List<Tour> tours = active(allTours);
        List<Tour> previousTours = active(previousAll);

        KpisDTO k = admin.kpis(tours, previousTours, List.of(), List.of(), 0, c.buckets());
        CollectesDTO collectes = admin.collectes(allTours, previousTours, c.buckets(), c.today());
        List<ActivityPointDTO> activity = admin.activity(tours, previousTours, List.of(), List.of(), c.buckets(), c.previousBuckets());
        List<Resource> inventory = new ArrayList<>();
        LOGISTIC_CATEGORIES.forEach(category -> inventory.addAll(resourceStore.findAll(category, null)));
        ResourcesDTO resources = resources(inventory, tours, previousTours);

        Set<UUID> existing = inventory.stream().map(Resource::resourceId).collect(Collectors.toSet());
        KpiDTO mobilised = kpi((double) resources.usedInPeriod(), (double) resources.total(),
                resources.previousUsedInPeriod() == null ? null : (double) resources.previousUsedInPeriod(),
                c.buckets().stream().map(b -> (double) usedResources(AdminStatsServiceImpl.inTours(tours, b), existing).size()).toList(),
                null);
        List<KpiCardDTO> cards = List.of(
                new KpiCardDTO("resources", tr("Ressources logistiques", "Logistics resources"),
                        tr("Tracteurs, bennes, ouvriers et matériel enregistrés (état actuel).", "Registered tractors, trailers, workers and equipment (current state)."), KpiUnit.COUNT,
                        (double) resources.total(), null, null, null, List.of(), null,
                        resources.available() + tr(" disponible", " available") + (resources.available() > 1 ? "s" : "") + tr(" actuellement", " currently"), null, true),
                new KpiCardDTO("mobilised", tr("Ressources mobilisées", "Resources in use"),
                        tr("Ressources affectées à au moins une collecte non annulée de la période, sur les ressources enregistrées.", "Resources assigned to at least one non-cancelled collection over the period, out of registered resources."),
                        KpiUnit.COUNT, mobilised.value(), mobilised.total(), mobilised.previous(), mobilised.variationPercent(),
                        mobilised.sparkline(), null,
                        resources.total() > 0 ? tr("Taux de mobilisation ", "Utilisation rate ") + fr1(percent(resources.usedInPeriod(), resources.total())) + " %" : null,
                        true, false),
                card("collectes", tr("Collectes terminées", "Completed collections"), collectesHint(), KpiUnit.COUNT, k.collectes(), completionSub(collectes)),
                card("harvested", tr("Quantité récoltée", "Harvested quantity"), harvestHint(), KpiUnit.TONNES, k.harvested(), null),
                new KpiCardDTO("maintenance", tr("En maintenance", "Under maintenance"), tr("Ressources dont le statut actuel est « en maintenance ».", "Resources whose current status is « under maintenance »."),
                        KpiUnit.COUNT, (double) resources.maintenance(), (double) resources.total(), null, null, List.of(), null,
                        resources.lowStock() > 0 ? plural(resources.lowStock(), tr("matériel en stock bas", "low-stock item"), tr("matériels en stock bas", "low-stock items")) : null,
                        false, true));

        List<InsightDTO> insights = new ArrayList<>(scoped(
                admin.insights(k, admin.orchards(List.of(), List.of(), List.of()), emptyPressoirs(),
                        admin.quality(List.of(), List.of(), c.buckets()), collectes, List.of()),
                Set.of("COLLECTES_COMPLETION", "COLLECTES_OVERDUE", "HARVEST_QUANTITY_MISSING"),
                links("/collection-supervision", "/tours")));
        insights.addAll(resourceInsights(resources, tours.isEmpty()));

        ScopeDTO scope = new ScopeDTO(Role.LOGISTICS_MANAGER, tr("Responsable logistique", "Logistics manager"),
                tr("Pilotez la disponibilité et la mobilisation de vos ressources pour les collectes.", "Manage the availability and use of your resources for collections."),
                tr("Ressources logistiques et collectes de la coopérative", "The cooperative’s logistics resources and collections"),
                List.of(S_ACTIVITY, S_COLLECTES, S_RESOURCES, S_INSIGHTS),
                links("collectes", "/tours", "resources", "/resources/workers"));
        return new UserStatsResponse(scope, resolved(range, AdminStatsServiceImpl.dataUpdatedAt(allTours, List.of()), null), null,
                cards, List.of("harvested", "completed"), activity, null, collectes, null, null, null, resources, null, insights);
    }

    ResourcesDTO resources(List<Resource> inventory, List<Tour> tours, List<Tour> previousTours) {
        Set<UUID> existing = inventory.stream().map(Resource::resourceId).collect(Collectors.toSet());
        Map<UUID, long[]> usage = new HashMap<>();          // [collectes, terminées]
        Map<UUID, LocalDate> lastUsed = new HashMap<>();
        for (Tour tour : tours) {
            for (UUID id : resourceIds(tour)) {
                long[] acc = usage.computeIfAbsent(id, key -> new long[2]);
                acc[0]++;
                if (tour.getStatus() == TourStatus.COMPLETED) acc[1]++;
                LocalDate d = day(tour);
                lastUsed.merge(id, d, (a, b) -> b.isAfter(a) ? b : a);
            }
        }
        Map<UUID, Long> previousUsage = new HashMap<>();
        for (Tour tour : previousTours) resourceIds(tour).forEach(id -> previousUsage.merge(id, 1L, Long::sum));

        Map<ResourceCategory, List<Resource>> byCategory = new EnumMap<>(ResourceCategory.class);
        inventory.forEach(r -> byCategory.computeIfAbsent(r.category(), key -> new ArrayList<>()).add(r));
        List<ResourceCategoryStatsDTO> categories = new ArrayList<>();
        for (ResourceCategory category : LOGISTIC_CATEGORIES) {
            List<Resource> items = byCategory.getOrDefault(category, List.of());
            long used = items.stream().filter(r -> usage.containsKey(r.resourceId())).count();
            long assignments = items.stream().mapToLong(r -> usage.containsKey(r.resourceId()) ? usage.get(r.resourceId())[0] : 0).sum();
            categories.add(new ResourceCategoryStatsDTO(category, categoryLabel(category), items.size(),
                    status(items, Resource.STATUS_AVAILABLE), status(items, Resource.STATUS_IN_TOUR),
                    status(items, Resource.STATUS_MAINTENANCE), status(items, Resource.STATUS_UNAVAILABLE),
                    used, assignments, items.isEmpty() ? null : percent(used, items.size())));
        }
        List<ResourceUsageDTO> rows = inventory.stream()
                .map(r -> {
                    long[] acc = usage.getOrDefault(r.resourceId(), new long[2]);
                    return new ResourceUsageDTO(r.resourceId(), r.getNameOrMatricule(), r.category(), r.getStatus(),
                            acc[0], acc[1], previousUsage.getOrDefault(r.resourceId(), 0L), lastUsed.get(r.resourceId()));
                })
                .sorted(Comparator.comparingLong(ResourceUsageDTO::collectes).reversed()
                        .thenComparing(ResourceUsageDTO::name, Comparator.nullsLast(String::compareToIgnoreCase)))
                .limit(MAX_LIST_ITEMS)
                .toList();
        long lowStock = byCategory.getOrDefault(ResourceCategory.EQUIPMENT, List.of()).stream()
                .filter(e -> equipmentMapper.quantity(e) <= equipmentMapper.lowStockThreshold(e)).count();
        long usedNow = usedResources(tours, existing).size();
        Long usedBefore = previousTours.isEmpty() ? null : (long) usedResources(previousTours, existing).size();
        return new ResourcesDTO(inventory.size(), status(inventory, Resource.STATUS_AVAILABLE),
                status(inventory, Resource.STATUS_IN_TOUR), status(inventory, Resource.STATUS_MAINTENANCE),
                status(inventory, Resource.STATUS_UNAVAILABLE), lowStock, usedNow, usedBefore, categories, rows);
    }

    private static Set<UUID> resourceIds(Tour tour) {
        Set<UUID> ids = new HashSet<>();
        if (tour.getAssignedResources() == null) return ids;
        for (ResourceSnapshot snapshot : tour.getAssignedResources()) {
            if (snapshot != null && snapshot.getResourceId() != null
                    && LOGISTIC_CATEGORIES.contains(snapshot.getCategory())) ids.add(snapshot.getResourceId());
        }
        return ids;
    }

    /** Ressources encore enregistrées affectées à au moins une des collectes. */
    private static Set<UUID> usedResources(List<Tour> tours, Set<UUID> existing) {
        Set<UUID> used = new HashSet<>();
        tours.forEach(t -> resourceIds(t).forEach(id -> { if (existing.contains(id)) used.add(id); }));
        return used;
    }

    private static long status(List<Resource> resources, String status) {
        return resources.stream().filter(r -> status.equals(r.getStatus())).count();
    }

    private List<InsightDTO> resourceInsights(ResourcesDTO resources, boolean noTours) {
        List<InsightDTO> insights = new ArrayList<>();
        if (resources.maintenance() > 0) {
            insights.add(new InsightDTO("RESOURCES_MAINTENANCE", InsightSeverity.WARNING, tr("Ressources en maintenance", "Resources under maintenance"),
                    plural(resources.maintenance(), tr("ressource est", "resource is"), tr("ressources sont", "resources are")) + tr(" actuellement en maintenance sur ", " currently under maintenance out of ")
                            + resources.total() + tr(" enregistrée", " registered") + (resources.total() > 1 ? "s" : "") + ".",
                    String.valueOf(resources.maintenance()), "/resources/tractors"));
        }
        if (resources.lowStock() > 0) {
            insights.add(new InsightDTO("EQUIPMENT_LOW_STOCK", InsightSeverity.WARNING, tr("Stock de matériel bas", "Low equipment stock"),
                    plural(resources.lowStock(), tr("article de matériel a", "equipment item has"), tr("articles de matériel ont", "equipment items have"))
                            + tr(" une quantité inférieure ou égale au seuil d’alerte.", " a quantity at or below the alert threshold."),
                    String.valueOf(resources.lowStock()), "/resources/equipment"));
        }
        if (resources.previousUsedInPeriod() != null && resources.previousUsedInPeriod() > 0) {
            Double change = variation(resources.usedInPeriod(), resources.previousUsedInPeriod());
            if (change != null) {
                insights.add(new InsightDTO("RESOURCES_TREND", InsightSeverity.INFO, tr("Mobilisation des ressources", "Resource use"),
                        resources.usedInPeriod() + tr(" ressource(s) mobilisée(s) contre ", " resource(s) used vs ") + resources.previousUsedInPeriod()
                                + tr(" sur la période précédente.", " in the previous period."), signed(change) + " %", "/tours"));
            }
        }
        if (!noTours) {
            resources.usage().stream().filter(u -> u.collectes() > 0).findFirst().ifPresent(top ->
                    insights.add(new InsightDTO("TOP_RESOURCE", InsightSeverity.INFO, tr("Ressource la plus sollicitée", "Most used resource"),
                            Objects.requireNonNullElse(top.name(), tr("Une ressource", "A resource")) + " (" + categoryLabel(top.category()).toLowerCase()
                                    + tr(") a été affectée à ", ") was assigned to ") + plural(top.collectes(), tr("collecte", "collection"), tr("collectes", "collections")) + tr(" sur la période.", " over the period."),
                            String.valueOf(top.collectes()), null)));
            long idle = resources.usage().stream()
                    .filter(u -> u.collectes() == 0 && Resource.STATUS_AVAILABLE.equals(u.status())).count();
            if (idle > 0) {
                insights.add(new InsightDTO("RESOURCES_IDLE", InsightSeverity.INFO, tr("Ressources non mobilisées", "Unused resources"),
                        plural(idle, tr("ressource disponible n'a", "available resource was"), tr("ressources disponibles n'ont", "available resources were"))
                                + tr(" été affectée", " assigned") + (idle > 1 ? "s" : "") + tr(" à aucune collecte de la période.", " to no collection over the period."),
                        String.valueOf(idle), null));
            }
        }
        return insights;
    }

    /* =================================================================== */
    /* Demandes de récolte (agriculteur, responsable de collecte)            */
    /* =================================================================== */

    record RequestRow(UUID id, Instant createdAt, Instant updatedAt, String orchardName, String farmerName,
                      HarvestRequestType type, HarvestRequestStatus status, LocalDate preferredDate, Integer estimatedKg,
                      Instant scheduledDate) {
        LocalDate day() {
            return localDay(createdAt);
        }
    }

    private static RequestRow row(HarvestRequest r) {
        return new RequestRow(r.getKey().getId(), r.getCreatedAt(), r.getUpdatedAt(), r.getOrchardName(), r.getFarmerName(),
                r.getRequestType(), r.getStatus(), r.getPreferredDate(), r.getEstimatedQuantityKg(), r.getScheduledDate());
    }

    private static RequestRow row(HarvestRequestQueue q) {
        return new RequestRow(q.getKey().getRequestId(), q.getKey().getCreatedAt(), q.getUpdatedAt(), q.getOrchardName(),
                q.getFarmerName(), q.getRequestType(), q.getStatus(), q.getPreferredDate(), q.getEstimatedQuantityKg(),
                q.getScheduledDate());
    }

    RequestsDTO requests(List<RequestRow> rows, List<RequestRow> previousRows, Ctx c, boolean withFarmer) {
        Map<HarvestRequestStatus, Long> now = countByStatus(rows);
        Map<HarvestRequestStatus, Long> before = countByStatus(previousRows);
        List<RequestStatusCountDTO> byStatus = new ArrayList<>();
        for (HarvestRequestStatus status : HarvestRequestStatus.values()) {
            long count = now.getOrDefault(status, 0L);
            long previous = before.getOrDefault(status, 0L);
            if (count == 0 && previous == 0) continue;
            byStatus.add(new RequestStatusCountDTO(status, requestLabel(status), count, previousRows.isEmpty() ? null : previous));
        }
        long cancelled = now.getOrDefault(HarvestRequestStatus.CANCELLED, 0L);
        long scheduled = now.getOrDefault(HarvestRequestStatus.SCHEDULED, 0L) + now.getOrDefault(HarvestRequestStatus.COMPLETED, 0L);
        long considered = rows.size() - cancelled;
        double estimatedKg = 0;
        boolean anyEstimate = false;
        for (RequestRow row : rows) {
            if (row.estimatedKg() == null) continue;
            estimatedKg += row.estimatedKg();
            anyEstimate = true;
        }
        List<RequestBucketDTO> buckets = c.buckets().stream().map(b -> {
            List<RequestRow> inBucket = rows.stream().filter(r -> !r.day().isBefore(b[0]) && r.day().isBefore(b[1])).toList();
            long urgent = inBucket.stream().filter(r -> r.type() == HarvestRequestType.URGENT).count();
            return new RequestBucketDTO(b[0], b[1].minusDays(1), inBucket.size() - urgent, urgent);
        }).toList();
        List<RequestItemDTO> items = rows.stream()
                .sorted(Comparator.comparing(RequestRow::createdAt).reversed())
                .limit(MAX_LIST_ITEMS)
                .map(r -> new RequestItemDTO(r.id(), r.day(), r.orchardName(), withFarmer ? r.farmerName() : null, r.type(),
                        r.status(), r.preferredDate(), r.estimatedKg() == null ? null : tonnes((double) r.estimatedKg()),
                        r.scheduledDate() == null ? null : localDay(r.scheduledDate())))
                .toList();
        return new RequestsDTO(rows.size(), (long) previousRows.size(), variation(rows.size(), previousRows.size()),
                now.getOrDefault(HarvestRequestStatus.PENDING, 0L),
                rows.stream().filter(r -> r.type() == HarvestRequestType.URGENT).count(),
                anyEstimate ? tonnes(estimatedKg) : null, considered > 0 ? percent(scheduled, considered) : null,
                byStatus, buckets, items);
    }

    private static Map<HarvestRequestStatus, Long> countByStatus(List<RequestRow> rows) {
        Map<HarvestRequestStatus, Long> counts = new EnumMap<>(HarvestRequestStatus.class);
        rows.forEach(r -> { if (r.status() != null) counts.merge(r.status(), 1L, Long::sum); });
        return counts;
    }

    private static KpiCardDTO requestsCard(RequestsDTO requests, Ctx c, String label, String hint, String sub) {
        List<Double> spark = requests.buckets().stream().map(b -> (double) (b.planned() + b.urgent())).toList();
        return new KpiCardDTO("requests", label, hint, KpiUnit.COUNT, (double) requests.total(), null,
                requests.previousTotal() == null ? null : (double) requests.previousTotal(), requests.variationPercent(),
                spark, null, sub, null, false);
    }

    /** « N en attente · N acceptées à planifier · N récoltes réalisées » (statuts actuels des demandes de la période). */
    private static String requestsSub(RequestsDTO requests) {
        List<String> parts = new ArrayList<>();
        if (requests.pending() > 0) parts.add(requests.pending() + tr(" en attente", " pending"));
        long approved = count(requests, HarvestRequestStatus.APPROVED);
        if (approved > 0) parts.add(approved + tr(" acceptée", " accepted") + (approved > 1 && !oliveconnectBE.config.Lang.en() ? "s" : "") + tr(" à planifier", " to schedule"));
        long scheduled = count(requests, HarvestRequestStatus.SCHEDULED);
        if (scheduled > 0) parts.add(scheduled + tr(" planifiée", " scheduled") + (scheduled > 1 && !oliveconnectBE.config.Lang.en() ? "s" : ""));
        long done = count(requests, HarvestRequestStatus.COMPLETED);
        if (done > 0) parts.add(done + tr(" récolte", " harvest") + (done > 1 ? "s" : "") + tr(" réalisée", " completed") + (done > 1 && !oliveconnectBE.config.Lang.en() ? "s" : ""));
        long cancelled = count(requests, HarvestRequestStatus.CANCELLED);
        if (cancelled > 0) parts.add(cancelled + tr(" annulée(s) ou refusée(s)", " cancelled or rejected"));
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    static long count(RequestsDTO requests, HarvestRequestStatus status) {
        return requests.byStatus().stream().filter(s -> s.status() == status).mapToLong(RequestStatusCountDTO::count).sum();
    }

    private static List<InsightDTO> requestInsights(RequestsDTO requests, boolean manager) {
        List<InsightDTO> insights = new ArrayList<>();
        if (requests.pending() > 0) {
            insights.add(manager
                    ? new InsightDTO("REQUESTS_PENDING", InsightSeverity.WARNING, tr("Demandes à traiter", "Requests to handle"),
                        plural(requests.pending(), tr("demande déposée sur la période attend", "request submitted over the period is awaiting"), tr("demandes déposées sur la période attendent", "requests submitted over the period are awaiting"))
                                + tr(" votre validation.", " your validation."), String.valueOf(requests.pending()), "/harvest-requests")
                    : new InsightDTO("REQUESTS_PENDING", InsightSeverity.INFO, tr("Demandes en attente", "Pending requests"),
                        plural(requests.pending(), tr("de vos demandes attend", "of your requests is awaiting"), tr("de vos demandes attendent", "of your requests are awaiting"))
                                + tr(" la validation du responsable de collecte.", " the collection manager’s validation."), String.valueOf(requests.pending()), "/harvest-requests"));
        }
        if (manager) {
            long approved = count(requests, HarvestRequestStatus.APPROVED);
            if (approved > 0) {
                insights.add(new InsightDTO("REQUESTS_TO_SCHEDULE", InsightSeverity.WARNING, tr("Demandes acceptées à planifier", "Accepted requests to schedule"),
                        plural(approved, tr("demande acceptée n'est", "accepted request is"), tr("demandes acceptées ne sont", "accepted requests are")) + tr(" encore affectée", " not yet assigned")
                                + (approved > 1 ? "s" : "") + tr(" à aucune collecte : la récolte n'est pas organisée.", " to a collection: the harvest is not organised."),
                        String.valueOf(approved), "/harvest-requests"));
            }
            long urgentPending = requests.items().stream()
                    .filter(i -> i.type() == HarvestRequestType.URGENT && i.status() == HarvestRequestStatus.PENDING).count();
            if (urgentPending > 0) {
                insights.add(new InsightDTO("REQUESTS_URGENT", InsightSeverity.CRITICAL, tr("Demandes urgentes en attente", "Urgent requests pending"),
                        plural(urgentPending, tr("demande urgente n'est", "urgent request is"), tr("demandes urgentes ne sont", "urgent requests are")) + tr(" pas encore validée", " not yet validated")
                                + (urgentPending > 1 ? "s" : "") + ".", String.valueOf(urgentPending), "/harvest-requests"));
            }
        }
        if (requests.previousTotal() != null && requests.previousTotal() > 0 && requests.variationPercent() != null) {
            insights.add(new InsightDTO("REQUESTS_TREND", InsightSeverity.INFO, manager ? tr("Volume de demandes", "Request volume") : tr("Vos demandes", "Your requests"),
                    requests.total() + tr(" demande(s) déposée(s) contre ", " request(s) submitted vs ") + requests.previousTotal() + tr(" sur la période précédente.", " in the previous period."),
                    signed(requests.variationPercent()) + " %", "/harvest-requests"));
        }
        if (requests.scheduledRatePercent() != null) {
            insights.add(new InsightDTO("REQUESTS_SCHEDULED", InsightSeverity.INFO, tr("Demandes planifiées ou récoltées", "Requests scheduled or harvested"),
                    tr("Part des demandes non annulées de la période affectées à une collecte ou dont la récolte est réalisée.", "Share of the period’s non-cancelled requests assigned to a collection or already harvested."),
                    fr1(requests.scheduledRatePercent()) + " %", "/harvest-requests"));
        }
        return insights;
    }

    /* =================================================================== */
    /* Outils                                                                */
    /* =================================================================== */

    /** Tendance d'une quantité (seuil de variation configuré) ; aucune si la période précédente est vide. */
    private java.util.Optional<InsightDTO> trendInsight(String code, String subject, KpiDTO kpi, String unitText, String link) {
        Double change = kpi.variationPercent();
        if (change == null || kpi.previous() == null || kpi.previous() <= 0 || kpi.value() == null) return java.util.Optional.empty();
        String detail = fr2(kpi.value()) + " " + unitText + tr(" contre ", " vs ") + fr2(kpi.previous()) + tr(" sur la période précédente.", " in the previous period.");
        InsightDTO insight = change >= changeThreshold
                ? new InsightDTO(code + "_UP", InsightSeverity.SUCCESS, subject + tr(" en hausse", " up"), detail, signed(change) + " %", link)
                : change <= -changeThreshold
                ? new InsightDTO(code + "_DOWN", InsightSeverity.WARNING, subject + tr(" en baisse", " down"), detail, signed(change) + " %", link)
                : new InsightDTO(code + "_STABLE", InsightSeverity.INFO, subject + tr(" stables", " stable"), detail, signed(change) + " %", link);
        return java.util.Optional.of(insight);
    }

    /** Insights retenus pour le rôle ({@code codes} null : tous), liens remplacés par des routes du rôle. */
    static List<InsightDTO> scoped(List<InsightDTO> insights, Set<String> codes, Map<String, String> routes) {
        return insights.stream()
                .filter(i -> codes == null || codes.contains(i.code()))
                .map(i -> new InsightDTO(i.code(), i.severity(), i.title(), i.message(), i.value(),
                        i.link() == null ? null : routes.get(i.link())))
                .toList();
    }

    private static KpiCardDTO card(String key, String label, String hint, KpiUnit unit, KpiDTO kpi, String sub) {
        return new KpiCardDTO(key, label, hint, unit, kpi.value(), kpi.total(), kpi.previous(), kpi.variationPercent(),
                kpi.sparkline(), kpi.coverage(), sub, true, false);
    }

    /** Indicateur en pourcentage : la variation est un écart en points. */
    private static KpiCardDTO pointsCard(String key, String label, String hint, Double value, Double previous,
                                         List<Double> sparkline, String sub, Boolean higherIsBetter) {
        Double delta = value == null || previous == null ? null : round1(value - previous);
        return new KpiCardDTO(key, label, hint, KpiUnit.PERCENT, value, null, previous, delta, sparkline, null, sub,
                higherIsBetter, false);
    }

    private static String withHarvest(OrchardsDTO orchards) {
        return orchards.orchardsWithHarvest() > 0 ? orchards.orchardsWithHarvest() + tr(" verger(s) avec saisie", " orchard(s) with entries") : null;
    }

    private static String completionSub(CollectesDTO collectes) {
        return collectes.completionRatePercent() != null ? tr("Taux de réalisation ", "Completion rate ") + fr1(collectes.completionRatePercent()) + " %" : null;
    }

    private static PressoirsDTO emptyPressoirs() {
        return new PressoirsDTO(List.of(), 0, 0, null, null, null);
    }

    private static StatsPeriodDTO resolved(StatsPeriodDTO range, Instant dataUpdatedAt, Instant other) {
        Instant latest = dataUpdatedAt == null ? other : other == null || dataUpdatedAt.isAfter(other) ? dataUpdatedAt : other;
        return new StatsPeriodDTO(range.type(), range.from(), range.to(), range.previousFrom(), range.previousTo(),
                range.granularity(), Instant.now(), latest);
    }

    private static Map<String, String> links(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) map.put(pairs[i], pairs[i + 1]);
        return map;
    }

    private static String plural(long count, String singular, String pluralForm) {
        return count + " " + (count > 1 ? pluralForm : singular);
    }

    private static Instant startOf(LocalDate day) {
        return day.atStartOfDay(ResourceTime.ZONE).toInstant();
    }

    private static LocalDate localDay(Instant instant) {
        return instant.atZone(ResourceTime.ZONE).toLocalDate();
    }

    private static boolean within(LocalDate day, LocalDate first, LocalDate last) {
        return !day.isBefore(first) && !day.isAfter(last);
    }
}
