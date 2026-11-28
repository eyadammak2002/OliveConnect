package oliveconnectBE.service.impl;

import oliveconnectBE.dao.AgriculturalRecommendationRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.WeatherAlertRepository;
import oliveconnectBE.dao.WeatherSnapshotRepository;
import oliveconnectBE.dto.WeatherDtos.Alert;
import oliveconnectBE.dto.WeatherDtos.Bundle;
import oliveconnectBE.dto.WeatherDtos.Current;
import oliveconnectBE.dto.WeatherDtos.Daily;
import oliveconnectBE.dto.WeatherDtos.Hourly;
import oliveconnectBE.dto.WeatherDtos.OrchardWeather;
import oliveconnectBE.dto.WeatherDtos.Recommendation;
import oliveconnectBE.entities.AgriculturalRecommendation;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.WeatherAlert;
import oliveconnectBE.entities.WeatherRecordKey;
import oliveconnectBE.entities.WeatherSnapshot;
import oliveconnectBE.entities.WeatherSnapshotKey;
import oliveconnectBE.exception.ResourceNotFoundException;
import org.springframework.data.cassandra.core.CassandraTemplate;
import org.springframework.data.cassandra.core.InsertOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class WeatherServiceImpl {

    private static final Logger log = LoggerFactory.getLogger(WeatherServiceImpl.class);
    private static final Duration CACHE_DURATION = Duration.ofMinutes(15);

    private final OrchardRepository orchardRepository;
    private final WeatherSnapshotRepository snapshotRepository;
    private final WeatherAlertRepository alertRepository;
    private final AgriculturalRecommendationRepository recommendationRepository;
    private final CassandraTemplate cassandraTemplate;
    private final RestClient restClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String apiUrl;
    private final ConcurrentHashMap<UUID, Bundle> cache = new ConcurrentHashMap<>();
    private static final Duration PLANNING_CACHE_DURATION = Duration.ofMinutes(30);
    private static final int PLANNING_FORECAST_DAYS = 16;
    private final ConcurrentHashMap<String, PlanningForecast> planningCache = new ConcurrentHashMap<>();

    public WeatherServiceImpl(
            OrchardRepository orchardRepository,
            WeatherSnapshotRepository snapshotRepository,
            WeatherAlertRepository alertRepository,
            AgriculturalRecommendationRepository recommendationRepository,
            CassandraTemplate cassandraTemplate,
            @Value("${app.weather.api-url:https://api.open-meteo.com/v1/forecast}") String apiUrl) {
        this.orchardRepository = orchardRepository;
        this.snapshotRepository = snapshotRepository;
        this.alertRepository = alertRepository;
        this.recommendationRepository = recommendationRepository;
        this.cassandraTemplate = cassandraTemplate;
        this.restClient = RestClient.create();
        this.apiUrl = apiUrl;
    }

    public Bundle getForFarmer(UUID farmerId, UUID orchardId, boolean forceRefresh) {
        Orchard orchard = findOwnedOrchard(farmerId, orchardId);
        if (orchard.getLatitude() == null || orchard.getLongitude() == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Ce verger ne possède pas de coordonnées GPS.");
        }

        if (!forceRefresh) {
            Bundle cached = cache.get(orchardId);
            if (isFresh(cached)) return cached;

            var stored = snapshotRepository.findLatestByOrchardId(orchardId);
            if (stored.isPresent()) {
                Bundle snapshot = deserialize(stored.get().getPayload());
                if (isFresh(snapshot)) {
                    cache.put(orchardId, snapshot);
                    return snapshot;
                }
            }
        }

        return fetchAndSave(orchard);
    }

    public List<Alert> getAlerts(UUID farmerId, UUID orchardId) {
        findOwnedOrchard(farmerId, orchardId);
        return alertRepository.findByOrchardId(orchardId).stream()
                .map(row -> deserialize(row.getPayload(), Alert.class))
                .sorted(Comparator.comparing(Alert::generatedAt).reversed())
                .toList();
    }

    public List<Recommendation> getRecommendations(UUID farmerId, UUID orchardId) {
        findOwnedOrchard(farmerId, orchardId);
        return recommendationRepository.findByOrchardId(orchardId).stream()
                .map(row -> deserialize(row.getPayload(), Recommendation.class))
                .sorted(Comparator.comparing(Recommendation::generatedAt).reversed())
                .toList();
    }

    public List<OrchardWeather> getFarmerMap(UUID farmerId) {
        return orchardRepository.findByFarmerId(farmerId).stream()
                .filter(orchard -> orchard.getLatitude() != null && orchard.getLongitude() != null)
                .map(orchard -> {
                    Bundle bundle = getForFarmer(farmerId, orchard.getKey().getId(), false);
                    return new OrchardWeather(bundle.orchardId(), bundle.orchardName(), bundle.location(),
                            bundle.latitude(), bundle.longitude(), bundle.current(), bundle.alerts());
                })
                .toList();
    }

    /**
     * Prévisions journalières (jusqu'à 16 jours) pour une position GPS, utilisées par le calendrier
     * de planification des tournées. Mise en cache 30 min par coordonnées arrondies (~1 km).
     * Retourne une liste vide si le service météo est indisponible (le calendrier reste utilisable).
     */
    public List<Daily> planningForecast(double latitude, double longitude) {
        String cacheKey = String.format(java.util.Locale.ROOT, "%.2f,%.2f", latitude, longitude);
        PlanningForecast cached = planningCache.get(cacheKey);
        if (cached != null && Duration.between(cached.fetchedAt(), Instant.now()).compareTo(PLANNING_CACHE_DURATION) < 0) {
            return cached.days();
        }
        try {
            String uri = UriComponentsBuilder.fromUriString(apiUrl)
                    .queryParam("latitude", latitude)
                    .queryParam("longitude", longitude)
                    .queryParam("daily", "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max")
                    .queryParam("forecast_days", PLANNING_FORECAST_DAYS)
                    .queryParam("timezone", "auto")
                    .queryParam("wind_speed_unit", "kmh")
                    .queryParam("precipitation_unit", "mm")
                    .build()
                    .encode()
                    .toUriString();
            JsonNode response = restClient.get().uri(uri).retrieve().body(JsonNode.class);
            if (response == null || response.path("daily").isMissingNode()) return List.of();
            List<Daily> days = readDaily(response);
            planningCache.put(cacheKey, new PlanningForecast(Instant.now(), days));
            return days;
        } catch (RestClientException exception) {
            log.warn("Open-Meteo planning forecast failed for {}: {}", cacheKey, exception.getMessage());
            return cached == null ? List.of() : cached.days();
        }
    }

    private record PlanningForecast(Instant fetchedAt, List<Daily> days) {}

    @Scheduled(fixedDelayString = "${app.weather.refresh-interval:PT30M}")
    public void refreshStaleForecasts() {
        orchardRepository.findAll().stream()
                .filter(orchard -> orchard.getLatitude() != null && orchard.getLongitude() != null)
                .filter(orchard -> !isFresh(cache.get(orchard.getKey().getId())))
                .forEach(orchard -> {
                    try {
                        fetchAndSave(orchard);
                    } catch (RestClientException | ResponseStatusException exception) {
                        log.warn("Weather refresh failed for orchard {}: {}",
                                orchard.getKey().getId(), exception.getMessage());
                    }
                });
    }

    private Orchard findOwnedOrchard(UUID farmerId, UUID orchardId) {
        return orchardRepository.findById(new OrchardKey(farmerId, orchardId))
                .orElseThrow(() -> new ResourceNotFoundException("Verger introuvable."));
    }

    private boolean isFresh(Bundle bundle) {
        if (bundle == null || bundle.updatedAt() == null) return false;
        return Duration.between(Instant.parse(bundle.updatedAt()), Instant.now()).compareTo(CACHE_DURATION) < 0;
    }

    private Bundle fetchAndSave(Orchard orchard) {
        JsonNode response;
        try {
            String uri = UriComponentsBuilder.fromUriString(apiUrl)
                    .queryParam("latitude", orchard.getLatitude())
                    .queryParam("longitude", orchard.getLongitude())
                    .queryParam("current", "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,rain,showers,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m")
                    .queryParam("hourly", "temperature_2m,precipitation_probability,precipitation,relative_humidity_2m,wind_speed_10m,weather_code")
                    .queryParam("daily", "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max")
                    .queryParam("forecast_days", 7)
                    .queryParam("timezone", "auto")
                    .queryParam("temperature_unit", "celsius")
                    .queryParam("wind_speed_unit", "kmh")
                    .queryParam("precipitation_unit", "mm")
                    .build()
                    .encode()
                    .toUriString();
            response = restClient.get().uri(uri).retrieve().body(JsonNode.class);
        } catch (RestClientException exception) {
            log.warn("Open-Meteo request failed for orchard {}: {}",
                    orchard.getKey().getId(), exception.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service météo est momentanément indisponible.", exception);
        }
        if (response == null || response.path("current").isMissingNode()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "La réponse du service météo est indisponible.");
        }

        Instant fetchedAt = Instant.now();
        List<Hourly> hourly = readHourly(response);
        List<Daily> daily = readDaily(response);
        Current current = readCurrent(response, hourly, daily);
        List<Alert> alerts = createAlerts(orchard, current, daily);
        List<Recommendation> recommendations = createRecommendations(daily, fetchedAt);
        String location = String.join(", ", orchard.getDelegation(), orchard.getGovernorate());
        Bundle bundle = new Bundle(orchard.getKey().getId(), orchard.getName(), location,
                orchard.getLatitude(), orchard.getLongitude(), fetchedAt.toString(), current,
                hourly, daily, recommendations, alerts);

        WeatherSnapshot snapshot = new WeatherSnapshot();
        snapshot.setKey(new WeatherSnapshotKey(orchard.getKey().getId(), fetchedAt));
        snapshot.setPayload(serialize(bundle));
        cassandraTemplate.insert(snapshot, InsertOptions.builder().ttl(Duration.ofDays(30)).build());
        saveAlerts(orchard.getKey().getId(), alerts);
        saveRecommendations(orchard.getKey().getId(), recommendations);
        cache.put(orchard.getKey().getId(), bundle);
        return bundle;
    }

    private List<Hourly> readHourly(JsonNode response) {
        JsonNode hourly = response.path("hourly");
        JsonNode times = hourly.path("time");
        String currentTime = response.path("current").path("time").asText();
        int start = 0;
        while (start < times.size() && times.get(start).asText().compareTo(currentTime) < 0) start++;
        List<Hourly> result = new ArrayList<>();
        for (int i = start; i < Math.min(start + 24, times.size()); i++) {
            int code = at(hourly, "weather_code", i).asInt();
            result.add(new Hourly(times.get(i).asText(),
                    at(hourly, "temperature_2m", i).asDouble(),
                    at(hourly, "precipitation_probability", i).asInt(),
                    at(hourly, "precipitation", i).asDouble(),
                    at(hourly, "relative_humidity_2m", i).asInt(),
                    at(hourly, "wind_speed_10m", i).asDouble(),
                    code, condition(code)));
        }
        return result;
    }

    private List<Daily> readDaily(JsonNode response) {
        JsonNode daily = response.path("daily");
        JsonNode times = daily.path("time");
        JsonNode hourly = response.path("hourly");
        JsonNode hourlyTimes = hourly.path("time");
        List<Daily> result = new ArrayList<>();
        for (int i = 0; i < times.size(); i++) {
            String date = times.get(i).asText();
            int humidityTotal = 0;
            int humidityCount = 0;
            for (int hour = 0; hour < hourlyTimes.size(); hour++) {
                if (hourlyTimes.get(hour).asText().startsWith(date)) {
                    humidityTotal += at(hourly, "relative_humidity_2m", hour).asInt();
                    humidityCount++;
                }
            }
            int humidity = humidityCount == 0 ? 0 : Math.round((float) humidityTotal / humidityCount);
            int code = at(daily, "weather_code", i).asInt();
            result.add(new Daily(date,
                    at(daily, "temperature_2m_min", i).asDouble(),
                    at(daily, "temperature_2m_max", i).asDouble(),
                    code, condition(code),
                    at(daily, "precipitation_sum", i).asDouble(),
                    at(daily, "precipitation_probability_max", i).asInt(),
                    humidity,
                    at(daily, "wind_speed_10m_max", i).asDouble(),
                    at(daily, "uv_index_max", i).asDouble(),
                    at(daily, "sunrise", i).asText(""),
                    at(daily, "sunset", i).asText("")));
        }
        return result;
    }

    private Current readCurrent(JsonNode response, List<Hourly> hourly, List<Daily> daily) {
        JsonNode current = response.path("current");
        int code = current.path("weather_code").asInt();
        Hourly currentHour = hourly.isEmpty() ? null : hourly.get(0);
        Daily currentDay = daily.isEmpty() ? null : daily.get(0);
        return new Current(current.path("time").asText(),
                current.path("temperature_2m").asDouble(),
                current.path("apparent_temperature").asDouble(),
                currentDay == null ? current.path("temperature_2m").asDouble()
                        : currentDay.minTemperature(),
                currentDay == null ? current.path("temperature_2m").asDouble()
                        : currentDay.maxTemperature(),
                condition(code), code,
                current.path("relative_humidity_2m").asInt(),
                current.path("wind_speed_10m").asDouble(),
                current.path("wind_direction_10m").asInt(),
                currentHour == null ? 0 : currentHour.precipitationProbability(),
                current.path("precipitation").asDouble(),
                current.path("pressure_msl").asDouble(),
                currentDay == null ? 0 : currentDay.uvIndex(),
                currentDay == null ? "" : currentDay.sunrise(),
                currentDay == null ? "" : currentDay.sunset());
    }

    private List<Alert> createAlerts(Orchard orchard, Current current, List<Daily> daily) {
        Instant generatedAt = Instant.now();
        List<Alert> alerts = new ArrayList<>();
        if (daily.stream().anyMatch(day -> day.precipitation() >= 20 || day.precipitationProbability() >= 80)) {
            alerts.add(alert(orchard, "PLUIE_IMPORTANTE", "high",
                    "Des précipitations importantes sont prévues dans les prochains jours.",
                    "Protégez le matériel de récolte et vérifiez l’état des accès au verger.", generatedAt));
        }
        if (daily.stream().anyMatch(day -> day.windSpeed() >= 55)) {
            alerts.add(alert(orchard, "VENT_FORT", "high",
                    "Des rafales soutenues sont prévues ; les conditions de travail peuvent être dégradées.",
                    "Évitez les travaux exposés pendant les périodes de vent fort.", generatedAt));
        }
        if (daily.stream().anyMatch(day -> day.maxTemperature() >= 38)) {
            alerts.add(alert(orchard, "CHALEUR", "high",
                    "Une température maximale d’au moins 38 °C est prévue.",
                    "Privilégiez les horaires frais, hydratez-vous et surveillez les travailleurs.", generatedAt));
        }
        if (daily.stream().anyMatch(day -> day.minTemperature() <= 2)) {
            alerts.add(alert(orchard, "GEL", "medium",
                    "Des températures proches du gel ou négatives sont prévues.",
                    "Surveillez les prévisions locales et inspectez les arbres après l’épisode.", generatedAt));
        }
        if (current.humidity() >= 90) {
            alerts.add(alert(orchard, "HUMIDITE_ELEVEE", "medium",
                    "L’humidité de l’air est très élevée ; le séchage des olives peut être ralenti.",
                    "Prévoyez une bonne aération et évitez de stocker les fruits humides en tas.", generatedAt));
        }
        if (!daily.isEmpty() && daily.stream().allMatch(day -> day.precipitation() < 1)) {
            alerts.add(alert(orchard, "VIGILANCE_SECHERESSE", "low",
                    "Aucune pluie significative n’apparaît dans les prévisions à 7 jours ; cela ne constitue pas un diagnostic de sécheresse.",
                    "Vérifiez l’humidité du sol et les besoins hydriques avec un conseiller agricole local.", generatedAt));
        }
        return alerts;
    }

    private Alert alert(Orchard orchard, String type, String severity, String description,
                        String prevention, Instant generatedAt) {
        return new Alert(UUID.randomUUID(), type, orchard.getName(), description, severity,
                generatedAt.toString(), prevention);
    }

    private List<Recommendation> createRecommendations(List<Daily> daily, Instant generatedAt) {
        List<Recommendation> recommendations = new ArrayList<>();
        List<Daily> favorableDays = daily.stream()
                .filter(day -> day.precipitation() < 1 && day.precipitationProbability() < 30
                        && day.windSpeed() < 35 && day.maxTemperature() < 35
                        && day.minTemperature() > 2)
                .toList();
        if (!favorableDays.isEmpty()) {
            String dates = favorableDays.stream().map(Daily::date).limit(3)
                    .collect(java.util.stream.Collectors.joining(", "));
            recommendations.add(new Recommendation(UUID.randomUUID(),
                    "Fenêtre météo favorable · " + favorableDays.size() + " jour(s)",
                    "Peu de pluie et vent modéré sont prévus notamment le " + dates
                            + ". Cette indication météo ne remplace pas l’évaluation de la maturité des olives.",
                    "low", generatedAt.toString(),
                    "Envisagez une récolte entre 8 h et 11 h et confirmez les conditions la veille."));
        }
        if (recommendations.isEmpty()) {
            recommendations.add(new Recommendation(UUID.randomUUID(), "Surveiller les conditions de récolte",
                    "Les prévisions ne réunissent pas les critères météo retenus pour un créneau favorable. Les conditions locales peuvent varier.",
                    "medium", generatedAt.toString(), "Consultez les prévisions horaires et réévaluez la planification avant la récolte."));
        }
        if (daily.stream().anyMatch(day -> day.precipitation() >= 20)) {
            recommendations.add(new Recommendation(UUID.randomUUID(), "Inspection après les pluies",
                    "Des cumuls de pluie élevés sont prévus ; les chemins et les zones basses peuvent être temporairement affectés.",
                    "medium", generatedAt.toString(), "Inspectez les accès et les zones de ruissellement après l’épisode."));
        }
        return recommendations;
    }

    private void saveAlerts(UUID orchardId, List<Alert> alerts) {
        for (Alert alert : alerts) {
            WeatherAlert entity = new WeatherAlert();
            entity.setKey(new WeatherRecordKey(orchardId, alert.id()));
            entity.setGeneratedAt(Instant.parse(alert.generatedAt()));
            entity.setPayload(serialize(alert));
            cassandraTemplate.insert(entity, InsertOptions.builder().ttl(Duration.ofDays(90)).build());
        }
    }

    private void saveRecommendations(UUID orchardId, List<Recommendation> recommendations) {
        for (Recommendation recommendation : recommendations) {
            AgriculturalRecommendation entity = new AgriculturalRecommendation();
            entity.setKey(new WeatherRecordKey(orchardId, recommendation.id()));
            entity.setGeneratedAt(Instant.parse(recommendation.generatedAt()));
            entity.setPayload(serialize(recommendation));
            cassandraTemplate.insert(entity, InsertOptions.builder().ttl(Duration.ofDays(90)).build());
        }
    }

    private JsonNode at(JsonNode parent, String field, int index) {
        return parent.path(field).path(index);
    }

    private String condition(int code) {
        if (code == 0) return "Ensoleillé";
        if (code == 1) return "Majoritairement ensoleillé";
        if (code == 2) return "Partiellement nuageux";
        if (code == 3) return "Couvert";
        if (code == 45 || code == 48) return "Brouillard";
        if (code >= 51 && code <= 57) return "Bruine";
        if (code >= 61 && code <= 67) return "Pluie";
        if (code >= 71 && code <= 77) return "Neige";
        if (code >= 80 && code <= 82) return "Averses";
        if (code >= 85 && code <= 86) return "Averses de neige";
        if (code >= 95) return "Orage";
        return "Conditions variables";
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Impossible d’enregistrer les données météo.", exception);
        }
    }

    private Bundle deserialize(String payload) {
        return deserialize(payload, Bundle.class);
    }

    private <T> T deserialize(String payload, Class<T> type) {
        try {
            return objectMapper.readValue(payload, type);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Les données météo enregistrées sont illisibles.", exception);
        }
    }
}
