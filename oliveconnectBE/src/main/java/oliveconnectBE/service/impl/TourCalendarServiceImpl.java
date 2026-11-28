package oliveconnectBE.service.impl;

import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.TourCalendarResponse;
import oliveconnectBE.dto.TourCalendarResponse.Day;
import oliveconnectBE.dto.WeatherDtos.Daily;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Calendrier dynamique de planification : croise les tournées existantes (jours réservés)
 * et les prévisions de pluie Open-Meteo des vergers sélectionnés (jours à risque).
 */
@Service
public class TourCalendarServiceImpl {

    public static final String AVAILABLE = "AVAILABLE";
    public static final String RESERVED = "RESERVED";
    public static final String RAIN_RISK = "RAIN_RISK";
    public static final String PAST = "PAST";

    private static final int MAX_RANGE_DAYS = 62;
    private static final int MAX_WEATHER_LOCATIONS = 10;
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH);

    private final TourAllRepository tourAllRepository;
    private final HarvestRequestService harvestRequestService;
    private final OrchardRepository orchardRepository;
    private final WeatherServiceImpl weatherService;
    private final ZoneId zone;
    private final int rainRiskThreshold;

    public TourCalendarServiceImpl(TourAllRepository tourAllRepository,
                                   HarvestRequestService harvestRequestService,
                                   OrchardRepository orchardRepository,
                                   WeatherServiceImpl weatherService,
                                   @Value("${app.timezone:Africa/Tunis}") String zone,
                                   @Value("${app.tours.rain-risk-threshold:50}") int rainRiskThreshold) {
        this.tourAllRepository = tourAllRepository;
        this.harvestRequestService = harvestRequestService;
        this.orchardRepository = orchardRepository;
        this.weatherService = weatherService;
        this.zone = ZoneId.of(zone);
        this.rainRiskThreshold = rainRiskThreshold;
    }

    public TourCalendarResponse calendar(LocalDate from, LocalDate to, List<UUID> requestIds, UUID excludeTourId) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("La date de fin doit suivre la date de début.");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException("La période demandée est trop longue (" + MAX_RANGE_DAYS + " jours max).");
        }

        Map<LocalDate, List<String>> reservations = reservations(from, to, excludeTourId);
        WeatherByDay weather = weather(requestIds == null ? List.of() : requestIds);
        LocalDate today = LocalDate.now(zone);

        List<Day> days = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            List<String> reservedBy = reservations.getOrDefault(date, List.of());
            DayWeather dayWeather = weather.days().get(date);
            String status;
            if (date.isBefore(today)) {
                status = PAST;
            } else if (!reservedBy.isEmpty()) {
                status = RESERVED;
            } else if (dayWeather != null && dayWeather.probability() > rainRiskThreshold) {
                status = RAIN_RISK;
            } else {
                status = AVAILABLE;
            }
            days.add(new Day(date.toString(), status,
                    dayWeather == null ? null : dayWeather.probability(),
                    dayWeather == null ? null : dayWeather.precipitation(),
                    dayWeather == null ? null : dayWeather.condition(),
                    dayWeather == null ? List.of() : dayWeather.rainyOrchards(),
                    reservedBy));
        }
        return new TourCalendarResponse(from.toString(), to.toString(), rainRiskThreshold,
                weather.available(), weather.message(), days);
    }

    /** Refuse une date déjà occupée par une autre tournée (contrôle serveur du jour « rouge »). */
    public void ensureDateAvailable(Instant scheduledDate, UUID excludeTourId) {
        LocalDate day = scheduledDate.atZone(zone).toLocalDate();
        List<String> reservedBy = reservations(day, day, excludeTourId).getOrDefault(day, List.of());
        if (!reservedBy.isEmpty()) {
            throw new IllegalArgumentException("Le " + day.format(DAY_FORMAT)
                    + " est déjà réservé par une autre tournée (" + String.join(", ", reservedBy) + ").");
        }
    }

    private Map<LocalDate, List<String>> reservations(LocalDate from, LocalDate to, UUID excludeTourId) {
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();
        Map<LocalDate, List<String>> result = new HashMap<>();
        for (TourAll tour : tourAllRepository.findByScopeBetween(TourProjectionWriter.ALL_SCOPE, start, end)) {
            if (tour.getStatus() == TourStatus.CANCELLED) continue;
            if (excludeTourId != null && excludeTourId.equals(tour.getKey().getTourId())) continue;
            LocalDate day = tour.getKey().getScheduledDate().atZone(zone).toLocalDate();
            String label = tour.getTeamLeaderName() == null ? "Tournée planifiée" : tour.getTeamLeaderName();
            result.computeIfAbsent(day, ignored -> new ArrayList<>()).add(label);
        }
        return result;
    }

    /** Agrège les prévisions des vergers sélectionnés : on retient, par jour, le pire risque de pluie. */
    private WeatherByDay weather(List<UUID> requestIds) {
        if (requestIds.isEmpty()) {
            return new WeatherByDay(false,
                    "Sélectionnez des demandes pour afficher la météo de leurs vergers.", Map.of());
        }
        Map<String, Location> locations = new LinkedHashMap<>();
        for (UUID requestId : requestIds) {
            HarvestRequest request = harvestRequestService.getByRequestId(requestId);
            Location location = location(request);
            if (location == null) continue;
            String key = String.format(Locale.ROOT, "%.2f,%.2f", location.latitude(), location.longitude());
            locations.merge(key, location, (existing, added) -> existing.withOrchard(added.orchards().get(0)));
            if (locations.size() >= MAX_WEATHER_LOCATIONS) break;
        }
        if (locations.isEmpty()) {
            return new WeatherByDay(false, "Les vergers sélectionnés n'ont pas de coordonnées GPS.", Map.of());
        }

        Map<LocalDate, DayWeather> days = new HashMap<>();
        boolean anyForecast = false;
        for (Location location : locations.values()) {
            List<Daily> forecast = weatherService.planningForecast(location.latitude(), location.longitude());
            anyForecast |= !forecast.isEmpty();
            for (Daily daily : forecast) {
                LocalDate date = LocalDate.parse(daily.date());
                List<String> rainy = daily.precipitationProbability() > rainRiskThreshold ? location.orchards() : List.of();
                DayWeather current = new DayWeather(daily.precipitationProbability(), daily.precipitation(),
                        daily.condition(), rainy);
                days.merge(date, current, DayWeather::worst);
            }
        }
        if (!anyForecast) {
            return new WeatherByDay(false, "Service météo momentanément indisponible.", Map.of());
        }
        return new WeatherByDay(true, "Prévisions disponibles sur 16 jours.", days);
    }

    private Location location(HarvestRequest request) {
        Double latitude = request.getLatitude();
        Double longitude = request.getLongitude();
        String name = request.getOrchardName();
        if (latitude == null || longitude == null) {
            var orchard = orchardRepository.findById(new OrchardKey(request.getKey().getFarmerId(), request.getOrchardId()));
            if (orchard.isEmpty()) return null;
            latitude = orchard.get().getLatitude();
            longitude = orchard.get().getLongitude();
            name = orchard.get().getName();
        }
        if (latitude == null || longitude == null) return null;
        return new Location(latitude, longitude, List.of(Objects.requireNonNullElse(name, "Verger")));
    }

    private record Location(double latitude, double longitude, List<String> orchards) {
        Location withOrchard(String orchard) {
            List<String> merged = new ArrayList<>(orchards);
            if (!merged.contains(orchard)) merged.add(orchard);
            return new Location(latitude, longitude, merged);
        }
    }

    private record DayWeather(int probability, double precipitation, String condition, List<String> rainyOrchards) {
        DayWeather worst(DayWeather other) {
            DayWeather wetter = other.probability() > probability ? other : this;
            List<String> rainy = new ArrayList<>(rainyOrchards);
            for (String orchard : other.rainyOrchards()) if (!rainy.contains(orchard)) rainy.add(orchard);
            return new DayWeather(Math.max(probability, other.probability()),
                    Math.max(precipitation, other.precipitation()), wetter.condition(), rainy);
        }
    }

    private record WeatherByDay(boolean available, String message, Map<LocalDate, DayWeather> days) {}
}
