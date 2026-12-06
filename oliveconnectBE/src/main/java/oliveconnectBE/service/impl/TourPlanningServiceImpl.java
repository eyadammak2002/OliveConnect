package oliveconnectBE.service.impl;

import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.TourPlanningDtos.AvailableResourceDTO;
import oliveconnectBE.dto.TourPlanningDtos.CalendarDaySummaryDTO;
import oliveconnectBE.dto.TourPlanningDtos.DayWeatherDTO;
import oliveconnectBE.dto.TourPlanningDtos.OptimizeRouteRequest;
import oliveconnectBE.dto.TourPlanningDtos.OptimizedRouteDTO;
import oliveconnectBE.dto.TourPlanningDtos.PlanningContextDTO;
import oliveconnectBE.dto.TourPlanningDtos.PlanningRequestDTO;
import oliveconnectBE.dto.TourPlanningDtos.PressoirCapacityDTO;
import oliveconnectBE.dto.TourPlanningDtos.RouteStopDTO;
import oliveconnectBE.dto.WeatherDtos.Daily;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.BENNE_TYPE;
import static oliveconnectBE.entities.ResourceAttributes.BRAND;
import static oliveconnectBE.entities.ResourceAttributes.CAPACITY_TONS;
import static oliveconnectBE.entities.ResourceAttributes.DAILY_CAPACITY_KG;
import static oliveconnectBE.entities.ResourceAttributes.EQUIPMENT_TYPE;
import static oliveconnectBE.entities.ResourceAttributes.LATITUDE;
import static oliveconnectBE.entities.ResourceAttributes.LONGITUDE;
import static oliveconnectBE.entities.ResourceAttributes.MODEL;
import static oliveconnectBE.entities.ResourceAttributes.QUANTITY;
import static oliveconnectBE.entities.ResourceAttributes.SPECIALTY;

/**
 * Planification des tournées par date.
 *
 * <p>La réservation d'une ressource est <b>datée</b> : une ressource (ou un chef d'équipe) est occupée un jour
 * donné si elle figure dans une tournée non annulée de ce jour ({@code tours_all}, partition unique, plage
 * sur la colonne de clustering {@code scheduled_date}). Son statut global n'est donc pas modifié, ce qui la
 * laisse disponible les autres jours. De même, la capacité restante d'un pressoir pour un jour est sa capacité
 * journalière moins le tonnage estimé des tournées de ce jour qui lui sont destinées : annuler une tournée
 * libère automatiquement ressources et capacité.</p>
 */
@Service
public class TourPlanningServiceImpl {

    public static final String TEAM_LEADER = "TEAM_LEADER";
    private static final int MAX_WEATHER_LOCATIONS = 10;
    private static final int EXACT_ROUTE_LIMIT = 8;
    private static final double EARTH_RADIUS_KM = 6371.0088;

    private final TourAllRepository tourAllRepository;
    private final ResourceStore resources;
    private final UserRepository userRepository;
    private final HarvestRequestQueueRepository queueRepository;
    private final HarvestRequestService harvestRequestService;
    private final OrchardRepository orchardRepository;
    private final WeatherServiceImpl weatherService;
    private final ZoneId zone;
    private final int rainThreshold;
    private final double defaultLatitude;
    private final double defaultLongitude;

    public TourPlanningServiceImpl(TourAllRepository tourAllRepository,
                                   ResourceStore resources,
                                   UserRepository userRepository,
                                   HarvestRequestQueueRepository queueRepository,
                                   HarvestRequestService harvestRequestService,
                                   OrchardRepository orchardRepository,
                                   WeatherServiceImpl weatherService,
                                   @Value("${app.timezone:Africa/Tunis}") String zone,
                                   @Value("${app.tours.rain-risk-threshold:50}") int rainThreshold,
                                   @Value("${app.tours.default-latitude:34.7406}") double defaultLatitude,
                                   @Value("${app.tours.default-longitude:10.7603}") double defaultLongitude) {
        this.tourAllRepository = tourAllRepository;
        this.resources = resources;
        this.userRepository = userRepository;
        this.queueRepository = queueRepository;
        this.harvestRequestService = harvestRequestService;
        this.orchardRepository = orchardRepository;
        this.weatherService = weatherService;
        this.zone = ZoneId.of(zone);
        this.rainThreshold = rainThreshold;
        this.defaultLatitude = defaultLatitude;
        this.defaultLongitude = defaultLongitude;
    }

    public ZoneId zone() { return zone; }

    public int rainThreshold() { return rainThreshold; }

    // ------------------------------------------------------------------ calendrier mensuel

    public List<CalendarDaySummaryDTO> calendarSummary(YearMonth month, UUID excludeTourId) {
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        Map<LocalDate, DayOccupancy> occupancy = occupancy(from, to, excludeTourId);
        Inventory inventory = inventory();
        Map<LocalDate, DayRain> rain = rainByDay();
        List<CalendarDaySummaryDTO> days = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            days.add(summary(date, occupancy.getOrDefault(date, DayOccupancy.EMPTY), inventory, rain.get(date)));
        }
        return days;
    }

    // ------------------------------------------------------------------ contexte d'une date

    public PlanningContextDTO planningContext(LocalDate date, UUID excludeTourId) {
        DayAvailability day = availability(date, excludeTourId);
        return new PlanningContextDTO(date, day.summary(), plannableRequests(excludeTourId),
                groupedResources(day), List.copyOf(day.pressoirs().values()), weather(day.rain()));
    }

    /**
     * Disponibilités d'une date, utilisées par le contexte de planification et par les contrôles
     * bloquants de la création/modification de tournée.
     */
    public DayAvailability availability(LocalDate date, UUID excludeTourId) {
        DayOccupancy occupied = occupancy(date, date, excludeTourId).getOrDefault(date, DayOccupancy.EMPTY);
        Inventory inventory = inventory();
        DayRain rain = rainByDay().get(date);
        CalendarDaySummaryDTO summary = summary(date, occupied, inventory, rain);

        Map<ResourceCategory, Map<UUID, Resource>> free = new LinkedHashMap<>();
        for (ResourceCategory category : List.of(ResourceCategory.BENNE, ResourceCategory.TRACTOR,
                ResourceCategory.WORKER, ResourceCategory.EQUIPMENT)) {
            Map<UUID, Resource> byId = new LinkedHashMap<>();
            for (Resource resource : inventory.byCategory(category)) {
                if (!occupied.resourceIds().contains(resource.resourceId())) byId.put(resource.resourceId(), resource);
            }
            free.put(category, byId);
        }
        Map<UUID, User> leaders = new LinkedHashMap<>();
        for (User leader : inventory.teamLeaders()) {
            if (!occupied.teamLeaderIds().contains(leader.getId())) leaders.put(leader.getId(), leader);
        }
        Map<UUID, PressoirCapacityDTO> pressoirs = new LinkedHashMap<>();
        for (Resource pressoir : inventory.pressoirs()) {
            double capacity = number(pressoir.attribute(DAILY_CAPACITY_KG));
            double used = occupied.pressoirLoadKg().getOrDefault(pressoir.resourceId(), 0d);
            pressoirs.put(pressoir.resourceId(), new PressoirCapacityDTO(pressoir.resourceId(),
                    pressoir.getNameOrMatricule(), capacity, Math.max(0, capacity - used),
                    nullableNumber(pressoir.attribute(LATITUDE)), nullableNumber(pressoir.attribute(LONGITUDE))));
        }
        return new DayAvailability(summary, free, leaders, pressoirs, rain);
    }

    // ------------------------------------------------------------------ optimisation d'itinéraire

    public OptimizedRouteDTO optimizeRoute(OptimizeRouteRequest request) {
        if (new HashSet<>(request.requestIds()).size() != request.requestIds().size()) {
            throw new IllegalArgumentException("Un verger ne peut apparaître qu'une fois dans l'itinéraire.");
        }
        Resource pressoir = resources.getOrThrow(ResourceCategory.PRESSOIR, request.pressoirId(), "Pressoir introuvable : ");
        Double pressoirLat = nullableNumber(pressoir.attribute(LATITUDE));
        Double pressoirLng = nullableNumber(pressoir.attribute(LONGITUDE));
        if (pressoirLat == null || pressoirLng == null) {
            throw new IllegalArgumentException("Le pressoir « " + pressoir.getNameOrMatricule()
                    + " » n'a pas de coordonnées GPS : optimisation impossible.");
        }

        List<Point> located = new ArrayList<>();
        List<Point> unlocated = new ArrayList<>();
        for (UUID requestId : request.requestIds()) {
            Point point = point(harvestRequestService.getByRequestId(requestId));
            (point.hasCoordinates() ? located : unlocated).add(point);
        }
        Point destination = new Point(null, null, pressoir.getNameOrMatricule(), null, null, pressoirLat, pressoirLng);
        List<Point> ordered = located.size() <= EXACT_ROUTE_LIMIT
                ? exactRoute(located, destination)
                : twoOpt(nearestNeighbourFromDestination(located, destination), destination);

        List<RouteStopDTO> stops = new ArrayList<>();
        double total = 0;
        int order = 1;
        for (int i = 0; i < ordered.size(); i++) {
            Point current = ordered.get(i);
            Point next = i + 1 < ordered.size() ? ordered.get(i + 1) : destination;
            double leg = haversineKm(current, next);
            total += leg;
            stops.add(current.toStop(order++, round(leg)));
        }
        for (Point point : unlocated) stops.add(point.toStop(order++, null));
        return new OptimizedRouteDTO(stops, pressoir.resourceId(), pressoir.getNameOrMatricule(),
                pressoirLat, pressoirLng, round(total), unlocated.stream().map(Point::requestId).toList());
    }

    /** Distance orthodromique (formule de Haversine) en kilomètres. */
    static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    private static double haversineKm(Point a, Point b) {
        return haversineKm(a.latitude(), a.longitude(), b.latitude(), b.longitude());
    }

    /** Chemin ouvert le plus court passant par tous les vergers et se terminant au pressoir (recherche exhaustive). */
    private static List<Point> exactRoute(List<Point> points, Point destination) {
        if (points.size() <= 1) return List.copyOf(points);
        int n = points.size();
        int[] best = new int[n];
        double[] bestCost = {Double.MAX_VALUE};
        permute(points, destination, new int[n], new boolean[n], 0, 0, best, bestCost);
        List<Point> ordered = new ArrayList<>();
        for (int index : best) ordered.add(points.get(index));
        return ordered;
    }

    private static void permute(List<Point> points, Point destination, int[] current, boolean[] used,
                                int depth, double cost, int[] best, double[] bestCost) {
        if (cost >= bestCost[0]) return;
        int n = points.size();
        if (depth == n) {
            double total = cost + haversineKm(points.get(current[n - 1]), destination);
            if (total < bestCost[0]) {
                bestCost[0] = total;
                System.arraycopy(current, 0, best, 0, n);
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            if (used[i]) continue;
            used[i] = true;
            current[depth] = i;
            double leg = depth == 0 ? 0 : haversineKm(points.get(current[depth - 1]), points.get(i));
            permute(points, destination, current, used, depth + 1, cost + leg, best, bestCost);
            used[i] = false;
        }
    }

    /** Heuristique pour les grandes tournées : on remonte depuis le pressoir vers le verger le plus proche. */
    private static List<Point> nearestNeighbourFromDestination(List<Point> points, Point destination) {
        List<Point> remaining = new ArrayList<>(points);
        List<Point> reversed = new ArrayList<>();
        Point cursor = destination;
        while (!remaining.isEmpty()) {
            Point from = cursor;
            Point nearest = remaining.stream().min(Comparator.comparingDouble(p -> haversineKm(from, p))).orElseThrow();
            reversed.add(nearest);
            remaining.remove(nearest);
            cursor = nearest;
        }
        List<Point> ordered = new ArrayList<>(reversed.size());
        for (int i = reversed.size() - 1; i >= 0; i--) ordered.add(reversed.get(i));
        return ordered;
    }

    private static List<Point> twoOpt(List<Point> route, Point destination) {
        List<Point> best = new ArrayList<>(route);
        boolean improved = true;
        while (improved) {
            improved = false;
            for (int i = 0; i < best.size() - 1; i++) {
                for (int j = i + 1; j < best.size(); j++) {
                    List<Point> candidate = new ArrayList<>(best);
                    java.util.Collections.reverse(candidate.subList(i, j + 1));
                    if (routeLength(candidate, destination) + 1e-9 < routeLength(best, destination)) {
                        best = candidate;
                        improved = true;
                    }
                }
            }
        }
        return best;
    }

    private static double routeLength(List<Point> route, Point destination) {
        double total = 0;
        for (int i = 0; i < route.size(); i++) {
            total += haversineKm(route.get(i), i + 1 < route.size() ? route.get(i + 1) : destination);
        }
        return total;
    }

    private Point point(HarvestRequest request) {
        Double latitude = request.getLatitude();
        Double longitude = request.getLongitude();
        if (latitude == null || longitude == null) {
            var orchard = orchardRepository.findById(new OrchardKey(request.getKey().getFarmerId(), request.getOrchardId()));
            if (orchard.isPresent()) {
                latitude = orchard.get().getLatitude();
                longitude = orchard.get().getLongitude();
            }
        }
        return new Point(request.getKey().getId(), request.getOrchardId(), request.getOrchardName(),
                request.getFarmerName(), request.getEstimatedQuantityKg(), latitude, longitude);
    }

    private record Point(UUID requestId, UUID orchardId, String name, String farmerName, Integer quantityKg,
                         Double latitude, Double longitude) {
        boolean hasCoordinates() { return latitude != null && longitude != null; }

        RouteStopDTO toStop(int order, Double distanceToNextKm) {
            return new RouteStopDTO(order, requestId, orchardId, name, farmerName, latitude, longitude,
                    quantityKg, distanceToNextKm);
        }
    }

    // ------------------------------------------------------------------ occupation et inventaire

    private CalendarDaySummaryDTO summary(LocalDate date, DayOccupancy occupied, Inventory inventory, DayRain rain) {
        int bennes = countFree(inventory.byCategory(ResourceCategory.BENNE), occupied);
        int tractors = countFree(inventory.byCategory(ResourceCategory.TRACTOR), occupied);
        int leaders = (int) inventory.teamLeaders().stream()
                .filter(user -> !occupied.teamLeaderIds().contains(user.getId())).count();
        boolean past = date.isBefore(LocalDate.now(zone));
        int probability = rain == null ? 0 : rain.probability();
        boolean rainWarning = rain != null && probability > rainThreshold;
        boolean blocked = past || bennes == 0 || tractors == 0 || leaders == 0;
        return new CalendarDaySummaryDTO(date, occupied.toursCount(), probability, rainWarning, rain != null,
                rain == null ? null : rain.condition(), bennes, tractors, leaders, past, blocked);
    }

    private static int countFree(List<Resource> items, DayOccupancy occupied) {
        return (int) items.stream().filter(item -> !occupied.resourceIds().contains(item.resourceId())).count();
    }

    private Map<LocalDate, DayOccupancy> occupancy(LocalDate from, LocalDate to, UUID excludeTourId) {
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();
        Map<LocalDate, DayOccupancy> result = new HashMap<>();
        for (TourAll tour : tourAllRepository.findByScopeBetween(TourProjectionWriter.ALL_SCOPE, start, end)) {
            if (tour.getStatus() == TourStatus.CANCELLED) continue;
            if (excludeTourId != null && excludeTourId.equals(tour.getKey().getTourId())) continue;
            LocalDate day = tour.getKey().getScheduledDate().atZone(zone).toLocalDate();
            result.computeIfAbsent(day, ignored -> DayOccupancy.create()).add(tour);
        }
        return result;
    }

    private Inventory inventory() {
        Map<ResourceCategory, List<Resource>> available = new HashMap<>();
        for (ResourceCategory category : ResourceCategory.values()) {
            available.put(category, resources.findAll(category, true));
        }
        List<User> leaders = userRepository.findAll().stream()
                .filter(User::isEnabled)
                .filter(user -> Role.TEAM_LEADER.name().equals(user.getRole()))
                .sorted(Comparator.comparing(User::getFullName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        return new Inventory(available, leaders);
    }

    private List<PlanningRequestDTO> plannableRequests(UUID excludeTourId) {
        return queueRepository.findByScope("ALL").stream()
                .filter(row -> row.getStatus() == HarvestRequestStatus.APPROVED
                        || (excludeTourId != null && row.getStatus() == HarvestRequestStatus.SCHEDULED
                        && excludeTourId.equals(row.getTourId())))
                .sorted(Comparator.comparing((HarvestRequestQueue row) -> row.getRequestType() != HarvestRequestType.URGENT)
                        .thenComparing(HarvestRequestQueue::getPreferredDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(row -> row.getKey().getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::planningRequest)
                .toList();
    }

    private PlanningRequestDTO planningRequest(HarvestRequestQueue row) {
        Double latitude = row.getLatitude();
        Double longitude = row.getLongitude();
        String orchardName = row.getOrchardName();
        if ((latitude == null || longitude == null || orchardName == null) && row.getFarmerId() != null) {
            var orchard = orchardRepository.findById(new OrchardKey(row.getFarmerId(), row.getOrchardId()));
            if (orchard.isPresent()) {
                if (latitude == null) latitude = orchard.get().getLatitude();
                if (longitude == null) longitude = orchard.get().getLongitude();
                if (orchardName == null) orchardName = orchard.get().getName();
            }
        }
        return new PlanningRequestDTO(row.getKey().getRequestId(), row.getFarmerId(), row.getFarmerName(),
                row.getOrchardId(), orchardName, row.getRequestType(), row.getPreferredDate(),
                row.getEstimatedQuantityKg(), row.getUrgencyReason(), latitude, longitude);
    }

    private Map<String, List<AvailableResourceDTO>> groupedResources(DayAvailability day) {
        Map<String, List<AvailableResourceDTO>> grouped = new LinkedHashMap<>();
        grouped.put(TEAM_LEADER, day.freeTeamLeaders().values().stream()
                .map(user -> new AvailableResourceDTO(user.getId(), user.getFullName(), TEAM_LEADER,
                        "Chef d'équipe", null, null))
                .toList());
        for (var entry : day.freeResources().entrySet()) {
            grouped.put(entry.getKey().name(), entry.getValue().values().stream()
                    .sorted(Comparator.comparing(Resource::getNameOrMatricule, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .map(this::availableResource)
                    .toList());
        }
        return grouped;
    }

    private AvailableResourceDTO availableResource(Resource resource) {
        ResourceCategory category = resource.category();
        String details = switch (category) {
            case BENNE -> resource.attribute(BENNE_TYPE);
            case TRACTOR -> join(resource.attribute(BRAND), resource.attribute(MODEL));
            case WORKER -> resource.attribute(SPECIALTY);
            case EQUIPMENT -> resource.attribute(EQUIPMENT_TYPE);
            case PRESSOIR -> null;
        };
        Double capacity = category == ResourceCategory.BENNE ? benneCapacityKg(resource) : null;
        Integer quantity = category == ResourceCategory.EQUIPMENT
                ? (int) number(resource.attribute(QUANTITY)) : null;
        return new AvailableResourceDTO(resource.resourceId(), resource.getNameOrMatricule(), category.name(),
                details, capacity, quantity);
    }

    /**
     * Capacité d'une benne en kg. L'attribut historique s'appelle {@code capacityTons} mais l'écran
     * de gestion des bennes saisit et affiche la valeur en kg (« Capacité (kg) »).
     */
    public static double benneCapacityKg(Resource benne) {
        return number(benne.attribute(CAPACITY_TONS));
    }

    public static ResourceSnapshot snapshot(Resource resource) {
        return new ResourceSnapshot(resource.resourceId(), resource.getNameOrMatricule(), resource.category());
    }

    // ------------------------------------------------------------------ météo

    private DayWeatherDTO weather(DayRain rain) {
        if (rain == null) return new DayWeatherDTO(false, 0, false, null, null, rainThreshold);
        return new DayWeatherDTO(true, rain.probability(), rain.probability() > rainThreshold, rain.condition(),
                rain.precipitation(), rainThreshold);
    }

    /**
     * Prévisions Open-Meteo (16 jours, cache 30 min) agrégées sur les vergers des demandes approuvées :
     * on retient, par jour, le pire risque de pluie. Sans demande géolocalisée, on utilise la position
     * par défaut de la zone de collecte ({@code app.tours.default-latitude/longitude}).
     */
    private Map<LocalDate, DayRain> rainByDay() {
        Map<String, double[]> locations = new LinkedHashMap<>();
        for (HarvestRequestQueue row : queueRepository.findByScope("ALL")) {
            if (row.getStatus() != HarvestRequestStatus.APPROVED || row.getLatitude() == null || row.getLongitude() == null) continue;
            String key = String.format(Locale.ROOT, "%.2f,%.2f", row.getLatitude(), row.getLongitude());
            locations.putIfAbsent(key, new double[] {row.getLatitude(), row.getLongitude()});
            if (locations.size() >= MAX_WEATHER_LOCATIONS) break;
        }
        if (locations.isEmpty()) locations.put("default", new double[] {defaultLatitude, defaultLongitude});

        Map<LocalDate, DayRain> days = new HashMap<>();
        for (double[] location : locations.values()) {
            for (Daily daily : weatherService.planningForecast(location[0], location[1])) {
                DayRain current = new DayRain(daily.precipitationProbability(), daily.precipitation(), daily.condition());
                days.merge(LocalDate.parse(daily.date()), current, DayRain::worst);
            }
        }
        return days;
    }

    // ------------------------------------------------------------------ utilitaires

    private static double number(String value) {
        Double parsed = nullableNumber(value);
        return parsed == null ? 0 : parsed;
    }

    private static Double nullableNumber(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Double.valueOf(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String join(String first, String second) {
        String joined = (Objects.toString(first, "") + " " + Objects.toString(second, "")).trim();
        return joined.isEmpty() ? null : joined;
    }

    private static double round(double value) { return Math.round(value * 10) / 10.0; }

    public record DayAvailability(CalendarDaySummaryDTO summary,
                                  Map<ResourceCategory, Map<UUID, Resource>> freeResources,
                                  Map<UUID, User> freeTeamLeaders,
                                  Map<UUID, PressoirCapacityDTO> pressoirs,
                                  DayRain rain) {

        public int rainProbability() { return rain == null ? 0 : rain.probability(); }
    }

    public record DayRain(int probability, double precipitation, String condition) {
        DayRain worst(DayRain other) {
            DayRain wetter = other.probability() > probability ? other : this;
            return new DayRain(Math.max(probability, other.probability()),
                    Math.max(precipitation, other.precipitation()), wetter.condition());
        }
    }

    private record Inventory(Map<ResourceCategory, List<Resource>> available, List<User> teamLeaders) {
        List<Resource> byCategory(ResourceCategory category) { return available.getOrDefault(category, List.of()); }

        List<Resource> pressoirs() {
            return byCategory(ResourceCategory.PRESSOIR).stream()
                    .sorted(Comparator.comparing(Resource::getNameOrMatricule, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .toList();
        }
    }

    private record DayOccupancy(int[] count, Set<UUID> resourceIds, Set<UUID> teamLeaderIds,
                                Map<UUID, Double> pressoirLoadKg) {
        static final DayOccupancy EMPTY = new DayOccupancy(new int[1], Set.of(), Set.of(), Map.of());

        static DayOccupancy create() {
            return new DayOccupancy(new int[1], new HashSet<>(), new HashSet<>(), new HashMap<>());
        }

        int toursCount() { return count[0]; }

        // Un record compare les tableaux par référence : on compare leur contenu (SonarQube S6218).
        @Override
        public boolean equals(Object other) {
            return other instanceof DayOccupancy that
                    && Arrays.equals(count, that.count)
                    && resourceIds.equals(that.resourceIds)
                    && teamLeaderIds.equals(that.teamLeaderIds)
                    && pressoirLoadKg.equals(that.pressoirLoadKg);
        }

        @Override
        public int hashCode() {
            return Objects.hash(Arrays.hashCode(count), resourceIds, teamLeaderIds, pressoirLoadKg);
        }

        @Override
        public String toString() {
            return "DayOccupancy[count=" + Arrays.toString(count) + ", resourceIds=" + resourceIds
                    + ", teamLeaderIds=" + teamLeaderIds + ", pressoirLoadKg=" + pressoirLoadKg + "]";
        }

        void add(TourAll tour) {
            count[0]++;
            if (tour.getTeamLeaderId() != null) teamLeaderIds.add(tour.getTeamLeaderId());
            if (tour.getAssignedResources() != null) {
                for (ResourceSnapshot snapshot : tour.getAssignedResources()) resourceIds.add(snapshot.getResourceId());
            }
            if (tour.getPressoirId() != null && tour.getStops() != null) {
                double load = tour.getStops().stream()
                        .map(TourStop::getEstimatedQuantity)
                        .filter(Objects::nonNull)
                        .mapToDouble(Double::doubleValue)
                        .sum();
                pressoirLoadKg.merge(tour.getPressoirId(), load, Double::sum);
            }
        }
    }
}
