package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dao.TourByTeamLeaderRepository;
import oliveconnectBE.dto.AdminStatsDtos.CollecteItemDTO;
import oliveconnectBE.dto.AdminStatsDtos.InsightDTO;
import oliveconnectBE.dto.UserStatsDtos.KpiCardDTO;
import oliveconnectBE.dto.UserStatsDtos.UserStatsResponse;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestKey;
import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.HarvestRequestQueueKey;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.ReceiptByMillDayKey;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.TourByTeamLeader;
import oliveconnectBE.entities.TourByTeamLeaderKey;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.ReceiptStatus;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.events.BusinessEventStore;
import oliveconnectBE.exception.InvalidStatsQueryException;
import oliveconnectBE.mapper.EquipmentMapper;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserStatsServiceImplTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);

    @Mock private TourAllRepository tourAllRepository;
    @Mock private ReceiptByMillDayRepository receiptRepository;
    @Mock private MillRepository millRepository;
    @Mock private OrchardRepository orchardRepository;
    @Mock private BusinessEventStore eventStore;
    @Mock private TourByTeamLeaderRepository teamLeaderRepository;
    @Mock private HarvestRequestRepository requestRepository;
    @Mock private HarvestRequestQueueRepository queueRepository;
    @Mock private ResourceStore resourceStore;

    private UserStatsServiceImpl service;
    private final UUID me = UUID.randomUUID();
    private final UUID otherFarmer = UUID.randomUUID();
    private final UUID orchardMine = UUID.randomUUID();
    private final UUID orchardOther = UUID.randomUUID();
    private final Mill mill = mill("Pressoir Sfax", 1000);
    private final List<TourAll> tours = new ArrayList<>();
    private final List<ReceiptByMillDay> receipts = new ArrayList<>();

    @BeforeEach
    void setUp() {
        AdminStatsServiceImpl admin = new AdminStatsServiceImpl(tourAllRepository, receiptRepository, millRepository,
                orchardRepository, new TourDurations(eventStore), "09-01", "01-31", 15, 90);
        service = new UserStatsServiceImpl(admin, teamLeaderRepository, requestRepository, queueRepository,
                millRepository, orchardRepository, resourceStore, new EquipmentMapper(), 15);
        lenient().when(tourAllRepository.findByScopeBetween(eq(TourProjectionWriter.ALL_SCOPE), any(), any()))
                .thenAnswer(inv -> {
                    Instant from = inv.getArgument(1);
                    Instant to = inv.getArgument(2);
                    return tours.stream().filter(t -> !t.getKey().getScheduledDate().isBefore(from)
                            && t.getKey().getScheduledDate().isBefore(to)).toList();
                });
        lenient().when(receiptRepository.findByMillsAndDays(anyList(), anyList())).thenAnswer(inv -> {
            List<UUID> mills = inv.getArgument(0);
            List<LocalDate> days = inv.getArgument(1);
            return receipts.stream().filter(r -> mills.contains(r.getKey().getMillId())
                    && days.contains(r.getKey().getReceiptDay())).toList();
        });
        lenient().when(millRepository.findAll()).thenReturn(List.of(mill));
        lenient().when(orchardRepository.findAll()).thenReturn(List.of(orchard(me, orchardMine, "Jnen A"),
                orchard(otherFarmer, orchardOther, "Jnen B")));
        lenient().when(orchardRepository.findByFarmerId(me)).thenReturn(List.of(orchard(me, orchardMine, "Jnen A")));
        lenient().when(eventStore.timeline(any(), anyInt())).thenReturn(List.of());
    }

    /* ---------- Agriculteur ---------- */

    @Test
    void farmerSeesOnlyHisOrchardStopsAndNoTourLevelData() {
        tours.add(tour(TourStatus.COMPLETED, nov(10), 1000, stop(orchardMine, "Jnen A", 300.0), stop(orchardOther, "Jnen B", 700.0)));
        tours.add(tour(TourStatus.COMPLETED, nov(12), 900, stop(orchardOther, "Jnen B", 900.0)));
        lenient().when(requestRepository.findByFarmerId(me)).thenReturn(List.of(
                request(HarvestRequestStatus.PENDING, HarvestRequestType.URGENT, nov(5))));

        UserStatsResponse r = service.stats(me, Role.FARMER, "month", null, null, null, null, TODAY);

        assertEquals(0.3, kpi(r, "harvested").value());              // seule son étape
        assertEquals(1.0, kpi(r, "collectes").value());              // une seule collecte le concerne
        assertEquals(1, r.collectes().items().size());
        CollecteItemDTO item = r.collectes().items().get(0);
        assertEquals(List.of("Jnen A"), item.orchardNames());
        assertNull(item.teamLeaderName());
        assertNull(item.pressoirName());
        assertEquals(0.3, item.harvestedTonnes());                   // sa seule étape, jamais le total de la collecte
        assertEquals(1, r.orchards().ranking().size());
        assertEquals(orchardMine, r.orchards().ranking().get(0).orchardId());
        assertEquals(1, r.orchards().totalOrchards());
        assertNull(r.pressoirs());
        assertNull(r.quality());
        assertNull(r.receipts());
        assertNull(r.filters());
        assertEquals(1, r.requests().total());
        assertEquals(1, r.requests().pending());
        assertNull(r.requests().items().get(0).farmerName());
        assertFalse(r.activitySeries().contains("received"));
        assertTrue(r.insights().stream().allMatch(i -> i.link() == null || !i.link().startsWith("/harvest-monitoring")));
        verify(requestRepository).findByFarmerId(me);
        verify(queueRepository, never()).findByScopeBetween(any(), any(), any());
    }

    @Test
    void millFilterIsRefusedForRolesWithoutMillAccess() {
        for (Role role : List.of(Role.FARMER, Role.TEAM_LEADER, Role.LOGISTICS_MANAGER)) {
            assertThrows(InvalidStatsQueryException.class,
                    () -> service.stats(me, role, "month", null, null, null, mill.getId(), TODAY));
        }
    }

    @Test
    void everyRoleCanUseEveryStatisticsPeriod() {
        for (Role role : Role.values()) {
            for (String period : List.of("week", "month", "season", "year", "custom")) {
                String from = period.equals("custom") ? "2026-11-01" : null;
                String to = period.equals("custom") ? "2026-11-30" : null;

                UserStatsResponse response = service.stats(me, role, period, from, to, null, null, TODAY);

                assertEquals(period.toUpperCase(java.util.Locale.ROOT), response.period().type().name(),
                        role + " should be able to query period " + period);
            }
        }
    }

    /* ---------- Chef d'équipe ---------- */

    @Test
    void teamLeaderReadsOnlyHisOwnPartition() {
        TourByTeamLeader mine = new TourByTeamLeader();
        mine.setKey(new TourByTeamLeaderKey(me, nov(10), UUID.randomUUID()));
        mine.setStatus(TourStatus.COMPLETED);
        mine.setHarvestedQuantityKg(800);
        mine.setStops(new ArrayList<>(List.of(stop(orchardMine, "Jnen A", 800.0))));
        mine.setPressoirName(mill.getName());
        lenient().when(teamLeaderRepository.findByTeamLeaderBetween(eq(me), any(), any()))
                .thenAnswer(inv -> {
                    Instant from = inv.getArgument(1);
                    Instant to = inv.getArgument(2);
                    return mine.getKey().getScheduledDate().isBefore(from) || !mine.getKey().getScheduledDate().isBefore(to)
                            ? List.of() : List.of(mine);
                });

        UserStatsResponse r = service.stats(me, Role.TEAM_LEADER, "month", null, null, null, null, TODAY);

        assertEquals(0.8, kpi(r, "harvested").value());
        assertFalse(r.kpis().stream().anyMatch(k -> k.key().equals("collected")));
        assertEquals(1.0, kpi(r, "orchards").total());
        assertEquals(1, r.collectes().total());
        assertNull(r.pressoirs());
        verify(tourAllRepository, never()).findByScopeBetween(any(), any(), any());
        assertTrue(r.scope().links().values().stream().allMatch(link -> link.startsWith("/team-leader/")));
    }

    @Test
    void tourCompletedBeforeItsScheduledDateCountsOnItsRealDay() {
        // Planifiée le 8 décembre, démarrée et clôturée le 25 novembre : la récolte appartient à novembre.
        Instant scheduled = TODAY.plusDays(8).atTime(6, 0).atZone(ResourceTime.ZONE).toInstant();
        TourAll early = tour(TourStatus.COMPLETED, scheduled, 3094, stop(orchardMine, "Jnen A", 94.0), stop(orchardOther, "Jnen B", 3000.0));
        early.setUpdatedAt(nov(25));
        tours.add(early);
        // Planifiée plus tard et pas encore démarrée : hors période.
        tours.add(tour(TourStatus.PLANNED, scheduled, null, stop(orchardMine, "Jnen A", null)));

        UserStatsResponse farmer = service.stats(me, Role.FARMER, "month", null, null, null, null, TODAY);
        UserStatsResponse admin = service.stats(me, Role.ADMIN, "month", null, null, null, null, TODAY);

        assertEquals(0.09, kpi(farmer, "harvested").value());
        assertEquals(1.0, kpi(farmer, "collectes").value());
        assertEquals(1.0, kpi(farmer, "collectes").total());
        assertEquals(3.09, kpi(admin, "harvested").value());
        assertEquals(0, admin.collectes().overdue());
        assertTrue(farmer.activity().stream().anyMatch(p -> p.harvestedTonnes() != null && p.completedCollectes() == 1));
    }

    @Test
    void teamLeaderSeesAssignedRequestsWorkersAndOpenOperations() {
        UUID worker = UUID.randomUUID();
        TourByTeamLeader done = leaderTour(nov(10), TourStatus.COMPLETED, worker,
                stop(orchardMine, "Jnen A", 500.0), stop(orchardOther, "Jnen B", 400.0));
        done.getStops().forEach(s -> s.setStatus(HarvestRequestStatus.COMPLETED));
        TourByTeamLeader running = leaderTour(nov(28), TourStatus.IN_PROGRESS, worker, stop(orchardMine, "Jnen A", null));
        lenient().when(teamLeaderRepository.findByTeamLeaderBetween(eq(me), any(), any())).thenReturn(List.of(done, running));

        UserStatsResponse r = service.stats(me, Role.TEAM_LEADER, "month", null, null, null, null, TODAY);

        assertEquals(3.0, kpi(r, "requests").value());
        assertTrue(kpi(r, "requests").sub().startsWith("2 "));
        assertEquals(1.0, kpi(r, "workers").value());
        assertEquals(1.0, kpi(r, "collectes").value());
        assertTrue(kpi(r, "collectes").sub().contains("1 en cours"));
    }

    @Test
    void farmerActiveOrchardsFollowTheRecordedStatus() {
        Orchard active = orchard(me, orchardMine, "Jnen A");
        active.setOrchardStatus(oliveconnectBE.entities.enums.OrchardStatus.HARVESTING);
        Orchard inactive = orchard(me, UUID.randomUUID(), "Jnen C");
        inactive.setOrchardStatus(oliveconnectBE.entities.enums.OrchardStatus.INACTIVE);
        lenient().when(orchardRepository.findByFarmerId(me)).thenReturn(List.of(active, inactive));

        UserStatsResponse r = service.stats(me, Role.FARMER, "month", null, null, null, null, TODAY);

        assertEquals(1.0, kpi(r, "orchards").value());
        assertEquals(2.0, kpi(r, "orchards").total());
        assertTrue(kpi(r, "orchards").snapshot());
    }

    private TourByTeamLeader leaderTour(Instant date, TourStatus status, UUID worker, TourStop... stops) {
        TourByTeamLeader tour = new TourByTeamLeader();
        tour.setKey(new TourByTeamLeaderKey(me, date, UUID.randomUUID()));
        tour.setStatus(status);
        tour.setUpdatedAt(date);
        tour.setStops(new ArrayList<>(List.of(stops)));
        ResourceSnapshot snapshot = new ResourceSnapshot();
        snapshot.setResourceId(worker);
        snapshot.setCategory(ResourceCategory.WORKER);
        tour.setAssignedResources(new ArrayList<>(List.of(snapshot)));
        return tour;
    }

    @Test
    void pendingAcceptedAndPlannedRequestsAreNeverCountedAsHarvests() {
        // Demandes en attente, acceptée et planifiée ; collecte planifiée sans saisie.
        lenient().when(requestRepository.findByFarmerId(me)).thenReturn(List.of(
                request(HarvestRequestStatus.PENDING, HarvestRequestType.PLANNED, nov(3)),
                request(HarvestRequestStatus.APPROVED, HarvestRequestType.PLANNED, nov(4)),
                request(HarvestRequestStatus.SCHEDULED, HarvestRequestType.PLANNED, nov(5))));
        tours.add(tour(TourStatus.PLANNED, nov(20), null, stop(orchardMine, "Jnen A", null)));

        UserStatsResponse r = service.stats(me, Role.FARMER, "month", null, null, null, null, TODAY);

        assertNull(kpi(r, "harvested").value());                     // non renseignée, jamais 0 ni une estimation
        assertEquals(0.0, kpi(r, "collectes").value());               // aucune collecte terminée
        assertEquals(3.0, kpi(r, "requests").value());
        assertEquals(0, UserStatsServiceImpl.count(r.requests(), HarvestRequestStatus.COMPLETED));
        assertEquals("Acceptées, à planifier", r.requests().byStatus().stream()
                .filter(s -> s.status() == HarvestRequestStatus.APPROVED).findFirst().orElseThrow().label());
        assertTrue(r.activity().stream().allMatch(p -> p.harvestedTonnes() == null && p.completedCollectes() == 0));
    }

    @Test
    void adminSeesRequestsWithoutCollectedQuantity() {
        tours.add(tour(TourStatus.COMPLETED, nov(10), 1000, stop(orchardMine, "Jnen A", 1000.0)));

        UserStatsResponse r = service.stats(me, Role.ADMIN, "month", null, null, null, null, TODAY);

        assertEquals(List.of("requests", "harvested", "received", "collectes", "orchards"),
                r.kpis().stream().map(KpiCardDTO::key).toList());
        assertEquals(List.of("harvested", "received", "completed"), r.activitySeries());
        assertNotNull(r.requests());
        assertTrue(r.scope().sections().contains("requests"));
    }

    @Test
    void labelsFollowTheRequestLanguageWithoutChangingValues() {
        tours.add(tour(TourStatus.COMPLETED, nov(10), 1000, stop(orchardMine, "Jnen A", 1000.0)));
        UserStatsResponse fr = service.stats(me, Role.ADMIN, "month", null, null, null, null, TODAY);
        org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.ENGLISH);
        try {
            UserStatsResponse en = service.stats(me, Role.ADMIN, "month", null, null, null, null, TODAY);
            assertEquals("Quantité récoltée", kpi(fr, "harvested").label());
            assertEquals("Harvested quantity", kpi(en, "harvested").label());
            assertEquals(kpi(fr, "harvested").value(), kpi(en, "harvested").value());
            assertEquals("The whole cooperative", en.scope().perimeter());
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
        }
    }

    /* ---------- Responsable du pressoir ---------- */

    @Test
    void millManagerGetsReceiptsQualityAndPressoirsOnly() {
        receipts.add(receipt(LocalDate.of(2026, 11, 10), 2000, ReceiptQuality.GOOD, ReceiptStatus.VALIDATED));
        receipts.add(receipt(LocalDate.of(2026, 11, 11), 500, ReceiptQuality.POOR, ReceiptStatus.REFUSED));

        UserStatsResponse r = service.stats(me, Role.MILL_MANAGER, "month", null, null, null, null, TODAY);

        assertEquals(2.0, kpi(r, "received").value());
        assertEquals(2.0, kpi(r, "receipts").value());
        assertEquals(1, r.receipts().refused());
        assertEquals(2, r.receipts().items().size());
        assertNotNull(r.quality());
        assertNotNull(r.pressoirs());
        assertNotNull(r.filters());
        assertNull(r.orchards());
        assertNull(r.collectes());
        assertNull(r.requests());
        assertEquals(List.of("received"), r.activitySeries());
        assertTrue(r.insights().stream().anyMatch(i -> i.code().equals("RECEIPTS_REFUSED")));
    }

    /* ---------- Responsable logistique ---------- */

    @Test
    void logisticsCountsResourcesAndMobilisation() {
        Resource tractor = resource(ResourceCategory.TRACTOR, "TR-1", Resource.STATUS_AVAILABLE);
        Resource benne = resource(ResourceCategory.BENNE, "BN-1", Resource.STATUS_MAINTENANCE);
        Resource equipment = resource(ResourceCategory.EQUIPMENT, "Caisses", Resource.STATUS_AVAILABLE);
        equipment.putAttribute("quantity", 2);
        equipment.putAttribute("lowStockThreshold", 5);
        lenient().when(resourceStore.findAll(any(), any())).thenReturn(List.of());
        lenient().when(resourceStore.findAll(ResourceCategory.TRACTOR, null)).thenReturn(List.of(tractor));
        lenient().when(resourceStore.findAll(ResourceCategory.BENNE, null)).thenReturn(List.of(benne));
        lenient().when(resourceStore.findAll(ResourceCategory.EQUIPMENT, null)).thenReturn(List.of(equipment));
        TourAll used = tour(TourStatus.COMPLETED, nov(10), 500, stop(orchardMine, "Jnen A", 500.0));
        used.setAssignedResources(new ArrayList<>(List.of(new ResourceSnapshot(tractor.resourceId(), "TR-1", ResourceCategory.TRACTOR))));
        tours.add(used);

        UserStatsResponse r = service.stats(me, Role.LOGISTICS_MANAGER, "month", null, null, null, null, TODAY);

        assertEquals(3, r.resources().total());
        assertEquals(1, r.resources().maintenance());
        assertEquals(1, r.resources().lowStock());
        assertEquals(1, r.resources().usedInPeriod());
        assertEquals(1.0, kpi(r, "mobilised").value());
        assertTrue(kpi(r, "resources").snapshot());
        assertNull(r.orchards());
        assertNull(r.pressoirs());
        assertTrue(r.insights().stream().anyMatch(i -> i.code().equals("EQUIPMENT_LOW_STOCK")));
    }

    /* ---------- Responsable de collecte & admin ---------- */

    @Test
    void collectionManagerAddsRequestsAndUsesHisRoutes() {
        tours.add(tour(TourStatus.PLANNED, nov(2), null, stop(orchardMine, "Jnen A", null)));
        HarvestRequestQueue queued = new HarvestRequestQueue();
        queued.setKey(new HarvestRequestQueueKey("ALL", nov(5), UUID.randomUUID()));
        queued.setStatus(HarvestRequestStatus.PENDING);
        queued.setRequestType(HarvestRequestType.URGENT);
        lenient().when(queueRepository.findByScopeBetween(eq("ALL"), any(), any())).thenAnswer(inv -> {
            Instant from = inv.getArgument(1);
            Instant to = inv.getArgument(2);
            return queued.getKey().getCreatedAt().isBefore(from) || !queued.getKey().getCreatedAt().isBefore(to)
                    ? List.of() : List.of(queued);
        });

        UserStatsResponse r = service.stats(me, Role.COLLECTION_MANAGER, "month", null, null, null, null, TODAY);

        assertEquals(1, r.requests().total());
        assertTrue(r.scope().sections().contains("requests"));
        assertTrue(r.insights().stream().anyMatch(i -> i.code().equals("REQUESTS_URGENT")));
        for (InsightDTO insight : r.insights()) {
            assertTrue(insight.link() == null || !List.of("/harvest-monitoring", "/collection-supervision").contains(insight.link()),
                    insight.code() + " pointe vers une page réservée à l'administrateur");
        }
    }

    @Test
    void adminKeepsGlobalStatistics() {
        tours.add(tour(TourStatus.COMPLETED, nov(10), 1000, stop(orchardMine, "Jnen A", 300.0), stop(orchardOther, "Jnen B", 700.0)));

        UserStatsResponse r = service.stats(me, Role.ADMIN, "month", null, null, null, null, TODAY);

        assertEquals(1.0, kpi(r, "harvested").value());
        assertEquals(2.0, kpi(r, "orchards").total());
        assertEquals(5, r.kpis().size());
        assertNotNull(r.pressoirs());
    }

    /* ---------- Outils ---------- */

    private static KpiCardDTO kpi(UserStatsResponse r, String key) {
        return r.kpis().stream().filter(k -> k.key().equals(key)).findFirst().orElseThrow();
    }

    private static Instant nov(int dayOfMonth) {
        return TODAY.withDayOfMonth(dayOfMonth).atTime(9, 0).atZone(ResourceTime.ZONE).toInstant();
    }

    private static TourStop stop(UUID orchardId, String name, Double harvested) {
        return TourStop.builder().requestId(UUID.randomUUID()).orchardId(orchardId).orchardName(name)
                .farmerName("Agriculteur").estimatedQuantity(1000.0).harvestedQuantity(harvested)
                .status(HarvestRequestStatus.SCHEDULED).stopOrder(1).build();
    }

    private TourAll tour(TourStatus status, Instant date, Integer harvestedKg, TourStop... stops) {
        TourAll tour = new TourAll();
        tour.setKey(new TourAllKey(TourProjectionWriter.ALL_SCOPE, date, UUID.randomUUID()));
        tour.setStatus(status);
        tour.setHarvestedQuantityKg(harvestedKg);
        tour.setPressoirId(mill.getId());
        tour.setPressoirName(mill.getName());
        tour.setTeamLeaderName("Chef");
        tour.setStops(new ArrayList<>(List.of(stops)));
        tour.setUpdatedAt(date);
        return tour;
    }

    private HarvestRequest request(HarvestRequestStatus status, HarvestRequestType type, Instant createdAt) {
        HarvestRequest request = new HarvestRequest();
        request.setKey(new HarvestRequestKey(me, UUID.randomUUID()));
        request.setStatus(status);
        request.setRequestType(type);
        request.setCreatedAt(createdAt);
        request.setOrchardName("Jnen A");
        request.setFarmerName("Moi");
        return request;
    }

    private static Orchard orchard(UUID farmerId, UUID id, String name) {
        Orchard orchard = new Orchard();
        orchard.setKey(new OrchardKey(farmerId, id));
        orchard.setName(name);
        return orchard;
    }

    private static Mill mill(String name, double dailyCapacityKg) {
        Mill mill = new Mill();
        mill.setId(UUID.randomUUID());
        mill.setName(name);
        mill.setDailyCapacityKg(dailyCapacityKg);
        mill.setActive(true);
        return mill;
    }

    private ReceiptByMillDay receipt(LocalDate day, double kg, ReceiptQuality quality, ReceiptStatus status) {
        ReceiptByMillDay receipt = new ReceiptByMillDay();
        receipt.setKey(new ReceiptByMillDayKey(mill.getId(), day, day.atTime(10, 0).atZone(ResourceTime.ZONE).toInstant(),
                UUID.randomUUID()));
        receipt.setWeightKg(kg);
        receipt.setQuality(quality);
        receipt.setStatus(status);
        return receipt;
    }

    private static Resource resource(ResourceCategory category, String name, String status) {
        Resource resource = new Resource(category, UUID.randomUUID());
        resource.setNameOrMatricule(name);
        resource.setStatus(status);
        return resource;
    }
}
