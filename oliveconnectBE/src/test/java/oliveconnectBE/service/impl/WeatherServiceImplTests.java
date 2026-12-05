package oliveconnectBE.service.impl;

import com.sun.net.httpserver.HttpServer;
import oliveconnectBE.dao.AgriculturalRecommendationRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.WeatherAlertRepository;
import oliveconnectBE.dao.WeatherSnapshotRepository;
import oliveconnectBE.dto.WeatherDtos.Bundle;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.WeatherSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.cassandra.core.CassandraTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Appels Open-Meteo économes : un seul appel par lot de vergers, pause sur quota (429),
 * et repli sur la dernière météo connue. Open-Meteo est simulé par un petit serveur HTTP local.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WeatherServiceImplTests {

    private static final String FORECAST = """
            {"current":{"time":"2026-12-04T12:00","temperature_2m":18.5,"apparent_temperature":17.0,
              "relative_humidity_2m":60,"wind_speed_10m":12.0,"wind_direction_10m":90,"weather_code":1,
              "precipitation":0.0,"pressure_msl":1015.0},
             "hourly":{"time":["2026-12-04T12:00"],"temperature_2m":[18.5],"precipitation_probability":[5],
              "precipitation":[0.0],"relative_humidity_2m":[60],"wind_speed_10m":[12.0],"weather_code":[1]},
             "daily":{"time":["2026-12-04"],"weather_code":[1],"temperature_2m_max":[21.0],"temperature_2m_min":[11.0],
              "sunrise":["2026-12-04T07:10"],"sunset":["2026-12-04T17:05"],"uv_index_max":[3.0],
              "precipitation_sum":[0.0],"precipitation_probability_max":[5],"wind_speed_10m_max":[15.0]}}
            """;
    private static final String DAILY_LIMIT =
            "{\"error\":true,\"reason\":\"Daily API request limit exceeded. Please try again tomorrow.\"}";

    @Mock private OrchardRepository orchardRepository;
    @Mock private WeatherSnapshotRepository snapshotRepository;
    @Mock private WeatherAlertRepository alertRepository;
    @Mock private AgriculturalRecommendationRepository recommendationRepository;
    @Mock private CassandraTemplate cassandraTemplate;

    private HttpServer server;
    private final List<String> queries = Collections.synchronizedList(new ArrayList<>());
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicReference<String> errorBody = new AtomicReference<>("");
    private WeatherServiceImpl service;

    @BeforeEach
    void startFakeOpenMeteo() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/forecast", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            queries.add(query);
            String body;
            if (status.get() == 200) {
                int locations = latitudesIn(query).length;
                body = locations == 1 ? FORECAST
                        : "[" + String.join(",", Collections.nCopies(locations, FORECAST)) + "]";
            } else {
                body = errorBody.get();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status.get(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        service = new WeatherServiceImpl(orchardRepository, snapshotRepository, alertRepository,
                recommendationRepository, cassandraTemplate,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/forecast");
        when(snapshotRepository.findLatestByOrchardId(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void stopFakeOpenMeteo() {
        server.stop(0);
    }

    @Test
    void refreshesAllStaleOrchardsWithASingleRequest() {
        when(orchardRepository.findAll()).thenReturn(List.of(orchard(34.71), orchard(34.72), orchard(34.73)));

        service.refreshStaleForecasts();

        assertEquals(1, queries.size(), "un seul appel Open-Meteo pour les 3 vergers");
        assertEquals(3, latitudesIn(queries.get(0)).length);
        verify(cassandraTemplate, atLeast(3)).insert(any(WeatherSnapshot.class), any());
    }

    @Test
    void stopsCallingOpenMeteoAfterDailyQuotaIsReached() {
        when(orchardRepository.findAll()).thenReturn(List.of(orchard(34.71), orchard(34.72)));
        status.set(429);
        errorBody.set(DAILY_LIMIT);

        service.refreshStaleForecasts();
        service.refreshStaleForecasts();
        service.planningForecast(34.71, 10.72);

        assertEquals(1, queries.size(), "plus aucun appel après le 429 journalier");
    }

    @Test
    void servesLastKnownWeatherWhenOpenMeteoIsUnavailable() throws Exception {
        Orchard orchard = orchard(34.71);
        when(orchardRepository.findById(any())).thenReturn(Optional.of(orchard));
        Bundle stale = staleBundleFor(orchard);
        WeatherSnapshot snapshot = mock(WeatherSnapshot.class);
        when(snapshot.getPayload()).thenReturn(new tools.jackson.databind.ObjectMapper().writeValueAsString(stale));
        when(snapshotRepository.findLatestByOrchardId(orchard.getKey().getId())).thenReturn(Optional.of(snapshot));
        status.set(429);
        errorBody.set(DAILY_LIMIT);

        Bundle served = service.getForFarmer(orchard.getKey().getFarmerId(), orchard.getKey().getId(), false);

        assertEquals(stale.updatedAt(), served.updatedAt(), "la dernière météo connue est servie");
    }

    @Test
    void stillFailsWhenThereIsNoWeatherAtAll() {
        Orchard orchard = orchard(34.71);
        when(orchardRepository.findById(any())).thenReturn(Optional.of(orchard));
        status.set(503);
        errorBody.set("{}");

        assertThrows(ResponseStatusException.class,
                () -> service.getForFarmer(orchard.getKey().getFarmerId(), orchard.getKey().getId(), false));
    }

    /** Produit un vrai Bundle via le service (Open-Meteo simulé), puis le vieillit d'un jour. */
    private Bundle staleBundleFor(Orchard orchard) {
        when(orchardRepository.findAll()).thenReturn(List.of(orchard));
        service.refreshStaleForecasts();
        Bundle fresh = service.getForFarmer(orchard.getKey().getFarmerId(), orchard.getKey().getId(), false);
        queries.clear();
        // nouveau service = cache mémoire vide, comme après un redémarrage
        service = new WeatherServiceImpl(orchardRepository, snapshotRepository, alertRepository,
                recommendationRepository, cassandraTemplate,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/forecast");
        return new Bundle(fresh.orchardId(), fresh.orchardName(), fresh.location(), fresh.latitude(),
                fresh.longitude(), Instant.now().minusSeconds(86_400).toString(), fresh.current(),
                fresh.hourly(), fresh.daily(), fresh.recommendations(), fresh.alerts());
    }

    private static Orchard orchard(double latitude) {
        Orchard orchard = new Orchard();
        orchard.setKey(new OrchardKey(UUID.randomUUID(), UUID.randomUUID()));
        orchard.setName("Verger " + latitude);
        orchard.setDelegation("Sakiet Ezzit");
        orchard.setGovernorate("Sfax");
        orchard.setLatitude(latitude);
        orchard.setLongitude(10.72);
        return orchard;
    }

    private static String[] latitudesIn(String query) {
        for (String part : query.split("&")) {
            if (part.startsWith("latitude=")) {
                return java.net.URLDecoder.decode(part.substring(9), StandardCharsets.UTF_8).split(",");
            }
        }
        return new String[0];
    }

    @Test
    void sanityCheckFakeServerCountsLocations() {
        assertTrue(latitudesIn("latitude=1%2C2&longitude=3%2C4").length == 2);
    }
}
