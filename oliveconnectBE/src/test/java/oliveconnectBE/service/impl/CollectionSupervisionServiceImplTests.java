package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionPointDTO;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionShareDTO;
import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionSupervisionResponse;
import oliveconnectBE.dto.CollectionSupervisionDtos.VehicleDTO;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.entities.BusinessEventByEntity;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.events.BusinessEventStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CollectionSupervisionServiceImplTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);

    @Mock private TourAllRepository tourAllRepository;
    @Mock private OrchardRepository orchardRepository;
    @Mock private BusinessEventStore eventStore;

    private CollectionSupervisionServiceImpl service;
    private final UUID orchardA = UUID.randomUUID();
    private final UUID orchardB = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CollectionSupervisionServiceImpl(tourAllRepository, orchardRepository, new TourDurations(eventStore));
        lenient().when(eventStore.timeline(any(), anyInt())).thenReturn(List.of());
    }

    @Test
    void computesKpisPointsDistributionAndDuration() {
        TourAll completed = tour(TourStatus.COMPLETED, day(28), null,
                stop(orchardA, "El Manzel", 35.7, 10.6, 2000.0, HarvestRequestStatus.COMPLETED),
                stop(orchardB, "Agareb", null, null, 1000.0, HarvestRequestStatus.COMPLETED));
        TourAll inProgress = tour(TourStatus.IN_PROGRESS, day(30), null,
                stop(orchardA, "El Manzel", 35.7, 10.6, null, HarvestRequestStatus.SCHEDULED));
        TourAll plannedTomorrow = tour(TourStatus.PLANNED, LocalDate.of(2026, 12, 1).atTime(8, 0)
                .atZone(ResourceTime.ZONE).toInstant(), null,
                stop(orchardB, "Agareb", null, null, null, HarvestRequestStatus.SCHEDULED));
        plannedTomorrow.setAssignedResources(new ArrayList<>(List.of(
                new ResourceSnapshot(UUID.randomUUID(), "TR-12", ResourceCategory.TRACTOR),
                new ResourceSnapshot(UUID.randomUUID(), "Ali", ResourceCategory.WORKER))));
        LocalDate start = TODAY.minusDays(6);
        when(tourAllRepository.findByScopeBetween(eq(TourProjectionWriter.ALL_SCOPE), eq(instant(start)), any()))
                .thenReturn(List.of(completed, inProgress, plannedTomorrow));
        when(tourAllRepository.findByScopeBetween(eq(TourProjectionWriter.ALL_SCOPE), eq(instant(start.minusDays(7))), any()))
                .thenReturn(List.of(tour(TourStatus.COMPLETED, day(20), 1500)));
        when(orchardRepository.findAll()).thenReturn(List.of(
                orchard(orchardA, "Monastir", null, null), orchard(orchardB, "Sfax", 34.7, 10.7)));
        Instant startedAt = day(28);
        when(eventStore.timeline(eq(completed.getKey().getTourId()), anyInt())).thenReturn(List.of(
                event(completed.getKey().getTourId(), "TOUR_COMPLETED", startedAt.plusSeconds(75 * 60)),
                event(completed.getKey().getTourId(), "TOUR_STARTED", startedAt)));

        CollectionSupervisionResponse response = service.supervision(7, TODAY);

        assertEquals(start, response.from());
        assertEquals(Granularity.DAY, response.granularity());
        assertEquals(1, response.summary().inProgressCount());
        assertEquals(1, response.summary().completedCount());
        assertEquals(1, response.summary().plannedCount());
        assertEquals(3000.0, response.summary().collectedKg());
        assertEquals(75.0, response.summary().averageDurationMinutes());
        assertEquals(1, response.summary().measuredDurations());
        assertEquals(1L, response.summary().previousCompletedCount());
        assertEquals(1500.0, response.summary().previousCollectedKg());

        // Une étape par lieu ; coordonnées du verger en repli quand l'étape n'en a pas.
        assertEquals(4, response.points().size());
        CollectionPointDTO planned = response.points().get(0);
        assertEquals(TourStatus.PLANNED, planned.status());
        assertEquals(34.7, planned.latitude());
        assertEquals("Sfax", planned.region());
        assertEquals(List.of(new VehicleDTO("TRACTOR", "TR-12")), planned.vehicles());

        List<CollectionShareDTO> regions = response.distribution().byRegion();
        assertEquals("Monastir", regions.get(0).label());
        assertEquals(66.7, regions.get(0).percent());
        assertEquals(3, response.distribution().byStatus().size());

        assertEquals(7, response.evolution().size());
        assertEquals(3000.0, response.evolution().get(4).collectedKg());
        assertEquals(3, response.recentOperations().size());
    }

    @Test
    void returnsEmptyStatesWithoutData() {
        when(tourAllRepository.findByScopeBetween(any(), any(), any())).thenReturn(List.of());
        when(orchardRepository.findAll()).thenReturn(List.of());

        CollectionSupervisionResponse response = service.supervision(90, TODAY);

        assertEquals(Granularity.WEEK, response.granularity());
        assertEquals(0.0, response.summary().collectedKg());
        assertNull(response.summary().averageDurationMinutes());
        assertNull(response.summary().previousCompletedCount());
        assertEquals(List.of(), response.distribution().byOrchard());
        assertEquals(List.of(), response.distribution().byStatus());
        assertEquals(List.of(), response.points());
    }

    @Test
    void rejectsInvalidPeriod() {
        assertThrows(IllegalArgumentException.class, () -> service.supervision(0, TODAY));
        assertThrows(IllegalArgumentException.class, () -> service.supervision(400, TODAY));
    }

    private static Instant instant(LocalDate date) {
        return date.atStartOfDay(ResourceTime.ZONE).toInstant();
    }

    private static Instant day(int dayOfMonth) {
        return LocalDate.of(2026, 11, dayOfMonth).atTime(9, 0).atZone(ResourceTime.ZONE).toInstant();
    }

    private static TourStop stop(UUID orchardId, String name, Double lat, Double lng, Double harvested,
                                 HarvestRequestStatus status) {
        return TourStop.builder().requestId(UUID.randomUUID()).orchardId(orchardId).orchardName(name)
                .farmerName("Agriculteur").latitude(lat).longitude(lng).estimatedQuantity(1000.0)
                .harvestedQuantity(harvested).status(status).stopOrder(1).build();
    }

    private static TourAll tour(TourStatus status, Instant date, Integer harvestedKg, TourStop... stops) {
        TourAll tour = new TourAll();
        tour.setKey(new TourAllKey(TourProjectionWriter.ALL_SCOPE, date, UUID.randomUUID()));
        tour.setStatus(status);
        tour.setTeamLeaderName("Chef");
        tour.setStops(new ArrayList<>(List.of(stops)));
        tour.setHarvestedQuantityKg(harvestedKg);
        tour.setCreatedAt(date.minusSeconds(86400));
        tour.setUpdatedAt(date);
        return tour;
    }

    private static Orchard orchard(UUID id, String governorate, Double lat, Double lng) {
        Orchard orchard = new Orchard();
        orchard.setKey(new OrchardKey(UUID.randomUUID(), id));
        orchard.setName("Verger");
        orchard.setGovernorate(governorate);
        orchard.setLatitude(lat);
        orchard.setLongitude(lng);
        return orchard;
    }

    private static BusinessEventByEntity event(UUID tourId, String type, Instant at) {
        BusinessEventByEntity event = new BusinessEventByEntity();
        event.setKey(new BusinessEventByEntity.Key(tourId, at, UUID.randomUUID()));
        event.setEntityId(tourId);
        event.setEventType(type);
        return event;
    }
}
