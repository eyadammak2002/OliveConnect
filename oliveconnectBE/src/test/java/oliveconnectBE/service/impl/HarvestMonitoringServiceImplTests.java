package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestMonitoringResponse;
import oliveconnectBE.dto.HarvestMonitoringDtos.OrchardHarvestProgressDTO;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HarvestMonitoringServiceImplTests {

    private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
    private static final LocalDate TO = LocalDate.of(2026, 11, 30);

    @Mock private TourAllRepository tourAllRepository;
    @Mock private OrchardRepository orchardRepository;

    private HarvestMonitoringServiceImpl service;
    private final UUID orchardA = UUID.randomUUID();
    private final UUID orchardB = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new HarvestMonitoringServiceImpl(tourAllRepository, orchardRepository);
    }

    @Test
    void aggregatesRecordedStopsAndKeepsUndistributedTotalsApart() {
        TourAll inProgress = tour(TourStatus.IN_PROGRESS, day(10), null,
                stop(orchardA, "El Manzel", 1000.0, 600.0, HarvestRequestStatus.SCHEDULED));
        TourAll completedNoStops = tour(TourStatus.COMPLETED, day(12), 900,
                stop(orchardB, "Agareb", 1200.0, null, HarvestRequestStatus.COMPLETED));
        TourAll planned = tour(TourStatus.PLANNED, day(20), null,
                stop(orchardA, "El Manzel", 500.0, null, HarvestRequestStatus.SCHEDULED));
        when(tourAllRepository.findByScopeBetween(eq(TourProjectionWriter.ALL_SCOPE), eq(instant(FROM)), any()))
                .thenReturn(List.of(inProgress, completedNoStops, planned));
        when(tourAllRepository.findByScopeBetween(eq(TourProjectionWriter.ALL_SCOPE), eq(instant(FROM.minusYears(1))), any()))
                .thenReturn(List.of());
        when(orchardRepository.findAll()).thenReturn(List.of(orchard(orchardA, "12.5"), orchard(orchardB, "8"),
                orchard(UUID.randomUUID(), "3")));

        HarvestMonitoringResponse response = service.monitoring(FROM, TO, null);

        assertEquals(Granularity.DAY, response.granularity());
        assertEquals(1, response.summary().inProgressCount());
        assertEquals(1, response.summary().completedCount());
        assertEquals(1, response.summary().plannedCount());
        assertEquals(1500.0, response.summary().totalHarvestedKg());
        assertEquals(900.0, response.summary().unallocatedKg());
        assertEquals(2, response.summary().orchardsWithActivity());
        assertEquals(3, response.summary().totalOrchards());
        assertNull(response.summary().previousHarvestedKg());

        OrchardHarvestProgressDTO a = response.orchards().stream().filter(o -> o.orchardId().equals(orchardA)).findFirst().orElseThrow();
        assertEquals(600.0, a.harvestedKg());
        assertEquals(1500.0, a.targetKg());
        assertEquals(40.0, a.progressPercent());
        assertEquals(new BigDecimal("12.5"), a.areaHa());
        assertEquals(TourStatus.IN_PROGRESS, a.status());
        assertEquals(2, a.stops().size());

        OrchardHarvestProgressDTO b = response.orchards().stream().filter(o -> o.orchardId().equals(orchardB)).findFirst().orElseThrow();
        assertEquals(0.0, b.harvestedKg());
        assertTrue(b.hasUnallocatedTour());
        assertNull(b.progressPercent(), "Aucun pourcentage quand la récolte n'est pas ventilée par verger");
        assertEquals(TourStatus.COMPLETED, b.status());

        assertEquals(1, response.distribution().shares().size());
        assertEquals(40.0, response.distribution().shares().get(0).percent());
        assertEquals(900.0, response.distribution().unallocatedKg());

        assertEquals(30, response.evolution().size());
        assertEquals(600.0, response.evolution().get(9).harvestedKg());
        assertEquals(900.0, response.evolution().get(11).harvestedKg());
        assertEquals(0, response.evolution().get(19).toursCount(), "Une tournée planifiée n'est pas une récolte");
        assertEquals(1500.0, response.evolution().stream().mapToDouble(p -> p.harvestedKg()).sum());
        assertEquals(3, response.recentOperations().size());
    }

    @Test
    void emptyDatabaseReturnsZerosWithoutInventedValues() {
        when(tourAllRepository.findByScopeBetween(any(), any(), any())).thenReturn(List.of());
        when(orchardRepository.findAll()).thenReturn(List.of());

        HarvestMonitoringResponse response = service.monitoring(FROM, TO, Granularity.WEEK);

        assertEquals(0, response.summary().totalHarvestedKg());
        assertEquals(0, response.summary().totalOrchards());
        assertNull(response.summary().previousCompletedCount());
        assertTrue(response.orchards().isEmpty());
        assertTrue(response.distribution().shares().isEmpty());
        assertTrue(response.recentOperations().isEmpty());
        assertFalse(response.evolution().isEmpty());
        assertTrue(response.evolution().stream().allMatch(p -> p.harvestedKg() == 0));
    }

    @Test
    void weekBucketsAreClippedToTheRequestedRange() {
        List<LocalDate[]> buckets = HarvestMonitoringServiceImpl.buckets(LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 18), Granularity.WEEK);
        assertEquals(3, buckets.size());
        assertEquals(LocalDate.of(2026, 11, 4), buckets.get(0)[0]);
        assertEquals(LocalDate.of(2026, 11, 9), buckets.get(0)[1]);
        assertEquals(LocalDate.of(2026, 11, 19), buckets.get(2)[1]);
    }

    @Test
    void rejectsInvalidRanges() {
        assertThrows(IllegalArgumentException.class, () -> service.monitoring(TO, FROM, null));
        assertThrows(IllegalArgumentException.class, () -> service.monitoring(FROM, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.monitoring(LocalDate.of(2020, 1, 1), TO, null));
    }

    @Test
    void seasonRunsFromSeptemberToFebruary() {
        LocalDate[] season = HarvestMonitoringServiceImpl.currentSeason(LocalDate.of(2027, 1, 15));
        assertEquals(LocalDate.of(2026, 9, 1), season[0]);
        assertEquals(LocalDate.of(2027, 2, 28), season[1]);
    }

    private static Instant instant(LocalDate date) {
        return date.atStartOfDay(ResourceTime.ZONE).toInstant();
    }

    private static Instant day(int dayOfMonth) {
        return LocalDate.of(2026, 11, dayOfMonth).atTime(9, 0).atZone(ResourceTime.ZONE).toInstant();
    }

    private static TourStop stop(UUID orchardId, String name, Double estimated, Double harvested, HarvestRequestStatus status) {
        return TourStop.builder().requestId(UUID.randomUUID()).orchardId(orchardId).orchardName(name)
                .farmerName("Agriculteur").estimatedQuantity(estimated).harvestedQuantity(harvested)
                .status(status).stopOrder(1).build();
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

    private static Orchard orchard(UUID id, String area) {
        Orchard orchard = new Orchard();
        orchard.setKey(new OrchardKey(UUID.randomUUID(), id));
        orchard.setName("Verger");
        orchard.setArea(new BigDecimal(area));
        return orchard;
    }
}
