package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.AdminStatsDtos.ActivityStatus;
import oliveconnectBE.dto.AdminStatsDtos.AdminStatsResponse;
import oliveconnectBE.dto.AdminStatsDtos.InsightDTO;
import oliveconnectBE.dto.AdminStatsDtos.OrchardRankDTO;
import oliveconnectBE.dto.AdminStatsDtos.PeriodType;
import oliveconnectBE.dto.AdminStatsDtos.PressoirStatsDTO;
import oliveconnectBE.dto.AdminStatsDtos.QualityShareDTO;
import oliveconnectBE.dto.AdminStatsDtos.StatsPeriodDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.entities.BusinessEventByEntity;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.ReceiptByMillDayKey;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.ReceiptStatus;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.events.BusinessEventStore;
import oliveconnectBE.exception.InvalidStatsQueryException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AdminStatsServiceImplTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    private static final LocalDate OCT = LocalDate.of(2026, 10, 1);

    @Mock private TourAllRepository tourAllRepository;
    @Mock private ReceiptByMillDayRepository receiptRepository;
    @Mock private MillRepository millRepository;
    @Mock private OrchardRepository orchardRepository;
    @Mock private BusinessEventStore eventStore;

    private AdminStatsServiceImpl service;
    private final UUID orchardA = UUID.randomUUID();
    private final UUID orchardB = UUID.randomUUID();
    private final UUID orchardC = UUID.randomUUID();
    private final Mill mill = mill("Pressoir Sfax", 1000);
    private final Mill otherMill = mill("Pressoir Agareb", 2000);
    /** Données « en base » : les dépôts simulés les filtrent comme Cassandra (plage de dates, partitions). */
    private final List<TourAll> tours = new ArrayList<>();
    private final List<ReceiptByMillDay> receipts = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new AdminStatsServiceImpl(tourAllRepository, receiptRepository, millRepository, orchardRepository,
                new TourDurations(eventStore), "09-01", "01-31", 15, 90);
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
        lenient().when(orchardRepository.findAll()).thenReturn(List.of(orchard(orchardA, "Jnen A", "Sfax"),
                orchard(orchardB, "Jnen B", "Mahdia"), orchard(orchardC, "Jnen C", null)));
        lenient().when(eventStore.timeline(any(), anyInt())).thenReturn(List.of());
    }

    /* ---------- Période ---------- */

    @Test
    void variationHandlesZeroAndNegative() {
        assertEquals(0.0, AdminStatsServiceImpl.variation(0, 0));
        assertNull(AdminStatsServiceImpl.variation(5, 0));
        assertEquals(-50.0, AdminStatsServiceImpl.variation(2, 4));
    }

    @Test
    void resolvesWeekMonthSeasonYearAndCustomPeriods() {
        StatsPeriodDTO week = service.resolvePeriod("week", null, null, null, TODAY); // lundi 30/11/2026
        assertEquals(PeriodType.WEEK, week.type());
        assertEquals(TODAY, week.from());
        assertEquals(TODAY.minusWeeks(1), week.previousFrom());
        assertEquals(Granularity.DAY, week.granularity());

        StatsPeriodDTO month = service.resolvePeriod("month", null, null, null, LocalDate.of(2026, 3, 31));
        assertEquals(LocalDate.of(2026, 3, 1), month.from());
        assertEquals(LocalDate.of(2026, 2, 1), month.previousFrom());
        assertEquals(LocalDate.of(2026, 2, 28), month.previousTo()); // ramené à la fin de février

        StatsPeriodDTO season = service.resolvePeriod("season", null, null, null, TODAY);
        assertEquals(LocalDate.of(2026, 9, 1), season.from());
        assertEquals(TODAY, season.to());
        assertEquals(LocalDate.of(2025, 9, 1), season.previousFrom());
        assertEquals(Granularity.WEEK, season.granularity());

        StatsPeriodDTO year = service.resolvePeriod("year", null, null, "month", TODAY);
        assertEquals(LocalDate.of(2026, 1, 1), year.from());
        assertEquals(Granularity.MONTH, year.granularity());

        StatsPeriodDTO custom = service.resolvePeriod("custom", "2026-11-01", "2026-11-10", null, TODAY);
        assertEquals(LocalDate.of(2026, 10, 22), custom.previousFrom());
        assertEquals(LocalDate.of(2026, 10, 31), custom.previousTo());
    }

    @Test
    void rejectsInvalidParameters() {
        assertThrows(InvalidStatsQueryException.class, () -> service.resolvePeriod("decade", null, null, null, TODAY));
        assertThrows(InvalidStatsQueryException.class, () -> service.resolvePeriod("season", "2026-01-01", null, null, TODAY));
        assertThrows(InvalidStatsQueryException.class, () -> service.resolvePeriod("custom", "2026-11-10", "2026-11-01", null, TODAY));
        assertThrows(InvalidStatsQueryException.class, () -> service.resolvePeriod("custom", "x", "2026-11-01", null, TODAY));
        assertThrows(InvalidStatsQueryException.class, () -> service.resolvePeriod("year", null, null, "day", TODAY));
        assertThrows(InvalidStatsQueryException.class, () -> service.resolvePeriod("year", null, null, "hour", TODAY));
        assertThrows(InvalidStatsQueryException.class, () -> service.stats("season", null, null, null, UUID.randomUUID(), TODAY));
    }

    /* ---------- Agrégats ---------- */

    @Test
    void keepsHarvestedAndReceivedQuantitiesDistinct() {
        TourAll completed = tour(TourStatus.COMPLETED, nov(10), 4200, mill,
                stop(orchardA, "Jnen A", 3000.0), stop(orchardB, "Jnen B", 1000.0));
        tours.add(completed);
        tours.add(tour(TourStatus.COMPLETED, nov(20), null, mill, stop(orchardA, "Jnen A", null)));    // sans quantité déclarée
        tours.add(tour(TourStatus.PLANNED, nov(25), null, mill, stop(orchardB, "Jnen B", null)));      // en retard
        tours.add(tour(TourStatus.IN_PROGRESS, nov(30), null, mill, stop(orchardA, "Jnen A", 500.0))); // saisie partielle
        tours.add(tour(TourStatus.CANCELLED, nov(12), 9000, mill, stop(orchardA, "Jnen A", 9000.0)));
        // Octobre : A 4 t + C 1 t récoltées, 5 t déclarées (C n'a plus d'activité en novembre).
        tours.add(tour(TourStatus.COMPLETED, OCT.withDayOfMonth(15).atTime(9, 0).atZone(ResourceTime.ZONE).toInstant(), 5000, mill,
                stop(orchardA, "Jnen A", 4000.0), stop(orchardC, "Jnen C", 1000.0)));

        receipts.add(receipt(mill, TODAY.withDayOfMonth(12), 20000, ReceiptQuality.EXCELLENT, ReceiptStatus.VALIDATED, 0.4));
        receipts.add(receipt(mill, TODAY.withDayOfMonth(12), 8000, ReceiptQuality.GOOD, ReceiptStatus.CLOSED, 0.6));
        receipts.add(receipt(mill, TODAY.withDayOfMonth(21), 2000, ReceiptQuality.POOR, ReceiptStatus.RECEIVED, 1.5));
        receipts.add(receipt(mill, TODAY.withDayOfMonth(22), 1000, ReceiptQuality.AVERAGE, ReceiptStatus.REFUSED, 2.0));
        receipts.add(receipt(mill, OCT.withDayOfMonth(12), 10000, ReceiptQuality.AVERAGE, ReceiptStatus.VALIDATED, 0.9));
        mill.setAvailableCapacityKg(600);

        Instant started = nov(10);
        lenient().when(eventStore.timeline(eq(completed.getKey().getTourId()), anyInt())).thenReturn(List.of(
                event(completed.getKey().getTourId(), "TOUR_COMPLETED", started.plusSeconds(90 * 60)),
                event(completed.getKey().getTourId(), "TOUR_STARTED", started)));

        AdminStatsResponse stats = service.stats("month", null, null, null, null, TODAY);

        assertEquals(LocalDate.of(2026, 11, 1), stats.period().from());
        assertEquals(Granularity.DAY, stats.period().granularity());
        assertNotNull(stats.period().dataUpdatedAt());

        // Récolté : les saisies par verger font foi (3 + 1 t, le total de clôture 4,2 t n'est pas ajouté) + 0,5 t
        // saisis sur la collecte en cours ; annulée exclue ; contre 5 t. Une collecte terminée sans quantité saisie.
        assertEquals(4.5, stats.kpis().harvested().value());
        assertEquals(5.0, stats.kpis().harvested().previous());
        assertEquals(-10.0, stats.kpis().harvested().variationPercent());
        assertNotNull(stats.kpis().harvested().coverage());
        // Réceptionné : poids non refusé.
        assertEquals(30.0, stats.kpis().received().value());
        assertEquals(10.0, stats.kpis().received().previous());
        assertEquals(2.0, stats.kpis().collectes().value());
        assertEquals(4.0, stats.kpis().collectes().total());
        assertEquals(2.0, stats.kpis().orchards().value());
        assertEquals(3.0, stats.kpis().orchards().total());

        // Activité : un intervalle sans saisie reste null ; la série précédente mesurée vaut 0.
        assertNull(stats.activity().get(0).harvestedTonnes());
        assertEquals(0.0, stats.activity().get(0).previousHarvestedTonnes());
        assertEquals(4.0, stats.activity().get(9).harvestedTonnes());
        assertEquals(1, stats.activity().get(9).completedCollectes());
        assertEquals(5.0, stats.activity().get(14).previousHarvestedTonnes());
        assertEquals(28.0, stats.activity().get(11).receivedTonnes());

        // Vergers.
        List<OrchardRankDTO> ranking = stats.orchards().ranking();
        assertEquals(List.of("Jnen A", "Jnen B", "Jnen C"), ranking.stream().map(OrchardRankDTO::name).toList());
        OrchardRankDTO a = ranking.get(0);
        assertEquals(3.5, a.harvestedTonnes());
        assertEquals(3.0, a.estimatedTonnes());
        assertEquals(3, a.collectes());
        assertEquals(2, a.completedCollectes());
        assertEquals(77.8, a.contributionPercent());
        assertEquals(-12.5, a.variationPercent());
        OrchardRankDTO c = ranking.get(2);
        assertNull(c.harvestedTonnes());
        assertEquals(ActivityStatus.INACTIVE, c.status());
        assertEquals(4.5, stats.orchards().totalTonnes());

        // Pressoir : charge = poids reçu / capacité de la période ; capacité disponible déclarée.
        PressoirStatsDTO pressoir = stats.pressoirs().items().get(0);
        assertEquals(30.0, pressoir.capacityTonnes());
        assertEquals(100.0, pressoir.loadPercent());
        assertEquals(0.0, pressoir.remainingTonnes());
        assertEquals(0.6, pressoir.availableTonnes());
        assertEquals(4, pressoir.collectes());
        assertEquals(4, pressoir.receipts());
        assertEquals(1, pressoir.refusedReceipts());
        assertEquals(1.0, pressoir.refusedTonnes());

        // Qualité : catégories enregistrées uniquement, part en poids et en nombre.
        assertEquals(4, stats.quality().totalLots());
        assertEquals("EXCELLENT", stats.quality().dominant());
        assertEquals(90.3, stats.quality().goodSharePercent());
        assertEquals(0.0, stats.quality().previousGoodSharePercent());
        QualityShareDTO average = stats.quality().items().stream().filter(i -> i.quality().equals("AVERAGE")).findFirst().orElseThrow();
        assertEquals(3.2, average.percent());
        assertEquals(25.0, average.lotsPercent());
        assertEquals(100.0, average.previousPercent());
        assertEquals(1L, average.previousLots());

        // Collectes (annulée comptée à part).
        assertEquals(5, stats.collectes().total());
        assertEquals(1, stats.collectes().cancelled());
        assertEquals(1, stats.collectes().overdue());
        assertEquals(50.0, stats.collectes().completionRatePercent());
        assertEquals(1L, stats.collectes().previousCompleted());
        assertEquals(100.0, stats.collectes().previousCompletionRatePercent());
        assertEquals(4.5, stats.collectes().harvestedTonnes());
        assertEquals(1, stats.collectes().completedWithoutQuantity());
        assertEquals(90.0, stats.collectes().averageDurationMinutes());
        assertEquals(1, stats.collectes().buckets().get(11).cancelled());

        assertEquals(List.of("PRODUCTION_STABLE", "TOP_ORCHARD", "ORCHARDS_INACTIVE", "COLLECTES_COMPLETION",
                "COLLECTES_OVERDUE", "HARVEST_QUANTITY_MISSING", "PRESSOIR_HIGH_LOAD", "QUALITY_UP", "RECEIPTS_REFUSED"),
                stats.insights().stream().map(InsightDTO::code).toList());
        assertTrue(stats.insights().stream().allMatch(i -> i.link() != null && i.message() != null));
    }

    @Test
    void unknownQuantitiesStayNullInsteadOfZero() {
        tours.add(tour(TourStatus.PLANNED, nov(10), null, mill, stop(orchardA, "Jnen A", null)));
        tours.add(tour(TourStatus.COMPLETED, OCT.withDayOfMonth(15).atTime(9, 0).atZone(ResourceTime.ZONE).toInstant(), 2000, mill,
                stop(orchardA, "Jnen A", 2000.0)));

        AdminStatsResponse stats = service.stats("month", null, null, null, null, TODAY);

        assertNull(stats.kpis().harvested().value());
        assertNull(stats.orchards().totalTonnes());
        assertNull(stats.orchards().ranking().get(0).harvestedTonnes());
        assertNull(stats.orchards().ranking().get(0).contributionPercent());
        // Verger actif sans saisie : évolution non comparable (jamais −100 % sur une récolte inconnue).
        assertEquals(2.0, stats.orchards().ranking().get(0).previousHarvestedTonnes());
        assertNull(stats.orchards().ranking().get(0).variationPercent());
        assertNull(stats.kpis().harvested().variationPercent());
        assertEquals(1.0, stats.kpis().orchards().value());
    }

    @Test
    void declaredTotalCountsOnlyWithoutPerOrchardEntriesAndNeverIncludesReceptions() {
        // Collecte terminée sans saisie par verger : le total déclaré par le chef d'équipe fait foi (non attribuable).
        tours.add(tour(TourStatus.COMPLETED, nov(10), 3000, mill, stop(orchardA, "Jnen A", null)));
        // Collecte planifiée et collecte en cours sans saisie : rien n'est récolté.
        tours.add(tour(TourStatus.PLANNED, nov(26), null, mill, stop(orchardB, "Jnen B", null)));
        tours.add(tour(TourStatus.IN_PROGRESS, nov(27), null, mill, stop(orchardC, "Jnen C", null)));
        // Réception au pressoir : mesure distincte, jamais ajoutée à la quantité récoltée.
        receipts.add(receipt(mill, TODAY.withDayOfMonth(11), 2800, ReceiptQuality.GOOD, ReceiptStatus.VALIDATED, null));

        AdminStatsResponse stats = service.stats("month", null, null, null, null, TODAY);

        assertEquals(3.0, stats.kpis().harvested().value());
        assertEquals(2.8, stats.kpis().received().value());
        assertNull(stats.orchards().totalTonnes());                       // aucune quantité attribuable à un verger
        assertEquals(1.0, stats.kpis().collectes().value());              // seule la collecte terminée
        assertEquals(3.0, stats.kpis().collectes().total());
        assertEquals(0, stats.collectes().completedWithoutQuantity());
        assertEquals(3.0, stats.collectes().items().stream().filter(i -> i.status() == TourStatus.COMPLETED)
                .findFirst().orElseThrow().harvestedTonnes());
        assertNull(stats.collectes().items().stream().filter(i -> i.status() == TourStatus.PLANNED)
                .findFirst().orElseThrow().harvestedTonnes());
        double activityHarvested = stats.activity().stream().map(p -> p.harvestedTonnes()).filter(java.util.Objects::nonNull)
                .mapToDouble(Double::doubleValue).sum();
        assertEquals(3.0, activityHarvested);                              // graphique = KPI
    }

    @Test
    void mostAvailablePressoirUsesDeclaredCapacity() {
        otherMill.setAvailableCapacityKg(1500);
        mill.setAvailableCapacityKg(200);
        lenient().when(millRepository.findAll()).thenReturn(List.of(mill, otherMill));
        tours.add(tour(TourStatus.PLANNED, nov(29), null, mill, stop(orchardA, "Jnen A", null)));
        tours.add(tour(TourStatus.PLANNED, nov(29), null, otherMill, stop(orchardB, "Jnen B", null)));

        AdminStatsResponse stats = service.stats("month", null, null, null, null, TODAY);

        assertEquals(otherMill.getId(), stats.pressoirs().mostAvailableId());
        assertTrue(stats.insights().stream().anyMatch(i -> i.code().equals("PRESSOIR_MOST_AVAILABLE") && i.value().equals("1,50 t")));
    }

    @Test
    void millFilterRestrictsToursAndReceipts() {
        lenient().when(millRepository.findAll()).thenReturn(List.of(mill, otherMill));
        tours.add(tour(TourStatus.COMPLETED, nov(10), 1000, mill, stop(orchardA, "Jnen A", 1000.0)));
        tours.add(tour(TourStatus.COMPLETED, nov(11), 5000, otherMill, stop(orchardB, "Jnen B", 5000.0)));
        receipts.add(receipt(mill, TODAY.withDayOfMonth(10), 1000, ReceiptQuality.GOOD, ReceiptStatus.VALIDATED, null));
        receipts.add(receipt(otherMill, TODAY.withDayOfMonth(11), 5000, ReceiptQuality.GOOD, ReceiptStatus.VALIDATED, null));

        AdminStatsResponse stats = service.stats("month", null, null, null, mill.getId(), TODAY);

        assertEquals(1.0, stats.kpis().harvested().value());
        assertEquals(1.0, stats.kpis().received().value());
        assertEquals(1, stats.pressoirs().items().size());
        assertEquals(2, stats.filters().mills().size());
        assertEquals(mill.getId(), stats.filters().millId());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> mills = ArgumentCaptor.forClass(List.class);
        verify(receiptRepository, atLeastOnce()).findByMillsAndDays(mills.capture(), anyList());
        assertTrue(mills.getAllValues().stream().allMatch(ids -> ids.equals(List.of(mill.getId()))));
    }

    @Test
    void receiptQueriesStayWithinCassandraInLimitAndCoverEveryPartition() {
        // Astra refuse une requête dont pressoirs × jours (IN) dépasse 20 : 30 pressoirs sur 40 jours.
        List<Mill> mills = new ArrayList<>();
        for (int i = 0; i < 30; i++) mills.add(mill("P" + i, 1000));
        LocalDate first = LocalDate.of(2026, 10, 1);
        LocalDate last = first.plusDays(39);

        service.loadReceipts(mills, first, last);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> millIds = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LocalDate>> days = ArgumentCaptor.forClass(List.class);
        verify(receiptRepository, atLeastOnce()).findByMillsAndDays(millIds.capture(), days.capture());
        java.util.Set<String> partitions = new java.util.HashSet<>();
        for (int call = 0; call < millIds.getAllValues().size(); call++) {
            List<UUID> ids = millIds.getAllValues().get(call);
            List<LocalDate> dayChunk = days.getAllValues().get(call);
            assertTrue(ids.size() * dayChunk.size() <= ASTRA_MAX_PARTITION_KEYS);
            ids.forEach(id -> dayChunk.forEach(d -> assertTrue(partitions.add(id + "/" + d), "partition lue deux fois")));
        }
        assertEquals(30 * 40, partitions.size());
    }

    /** Garde-fou Astra DB partition_keys_in_select_failure_threshold (valeur fixe, indépendante du code testé). */
    private static final int ASTRA_MAX_PARTITION_KEYS = 20;

    @Test
    void seasonWithThreeMillsNeverExceedsAstraPartitionLimit() {
        // Cas réel : 3 pressoirs, saison du 1er septembre au 2 décembre (93 jours) — auparavant 3 × 8 = 24 partitions.
        List<Mill> mills = List.of(mill("A", 1000), mill("B", 1000), mill("C", 1000));
        LocalDate first = LocalDate.of(2026, 9, 1);
        LocalDate last = LocalDate.of(2026, 12, 2);

        service.loadReceipts(mills, first, last);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> millIds = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LocalDate>> days = ArgumentCaptor.forClass(List.class);
        verify(receiptRepository, atLeastOnce()).findByMillsAndDays(millIds.capture(), days.capture());
        int covered = 0;
        for (int call = 0; call < millIds.getAllValues().size(); call++) {
            int partitions = millIds.getAllValues().get(call).size() * days.getAllValues().get(call).size();
            assertTrue(partitions <= ASTRA_MAX_PARTITION_KEYS, "requête de " + partitions + " partitions");
            covered += partitions;
        }
        assertEquals(3 * 93, covered);
    }

    @Test
    void emptyPeriodHasNoComparisonsNorInsights() {
        AdminStatsResponse stats = service.stats("week", null, null, null, null, TODAY);

        assertNull(stats.kpis().harvested().value());
        assertNull(stats.kpis().harvested().variationPercent());
        assertEquals(0.0, stats.kpis().received().value());
        assertNull(stats.kpis().received().previous());
        assertNull(stats.quality().goodSharePercent());
        assertTrue(stats.quality().items().isEmpty());
        assertNull(stats.collectes().completionRatePercent());
        assertNull(stats.collectes().averageDurationMinutes());
        assertNull(stats.period().dataUpdatedAt());
        assertTrue(stats.orchards().ranking().isEmpty());
        assertTrue(stats.insights().isEmpty());
        assertTrue(stats.activity().stream().allMatch(p -> p.previousHarvestedTonnes() == null && p.harvestedTonnes() == null));
    }

    /* ---------- Outils ---------- */

    private static Instant nov(int dayOfMonth) {
        return TODAY.withDayOfMonth(dayOfMonth).atTime(9, 0).atZone(ResourceTime.ZONE).toInstant();
    }

    private static TourStop stop(UUID orchardId, String name, Double harvested) {
        return TourStop.builder().requestId(UUID.randomUUID()).orchardId(orchardId).orchardName(name)
                .farmerName("Agriculteur").estimatedQuantity(1000.0).harvestedQuantity(harvested)
                .status(HarvestRequestStatus.SCHEDULED).stopOrder(1).build();
    }

    private static TourAll tour(TourStatus status, Instant date, Integer harvestedKg, Mill pressoir, TourStop... stops) {
        TourAll tour = new TourAll();
        tour.setKey(new TourAllKey(TourProjectionWriter.ALL_SCOPE, date, UUID.randomUUID()));
        tour.setStatus(status);
        tour.setHarvestedQuantityKg(harvestedKg);
        tour.setPressoirId(pressoir.getId());
        tour.setPressoirName(pressoir.getName());
        tour.setStops(new ArrayList<>(List.of(stops)));
        tour.setUpdatedAt(date);
        return tour;
    }

    private static Orchard orchard(UUID id, String name, String governorate) {
        Orchard orchard = new Orchard();
        orchard.setKey(new OrchardKey(UUID.randomUUID(), id));
        orchard.setName(name);
        orchard.setGovernorate(governorate);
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

    private static ReceiptByMillDay receipt(Mill mill, LocalDate day, double kg, ReceiptQuality quality, ReceiptStatus status,
                                            Double acidity) {
        ReceiptByMillDay receipt = new ReceiptByMillDay();
        receipt.setKey(new ReceiptByMillDayKey(mill.getId(), day, day.atTime(10, 0).atZone(ResourceTime.ZONE).toInstant(),
                UUID.randomUUID()));
        receipt.setWeightKg(kg);
        receipt.setQuality(quality);
        receipt.setStatus(status);
        receipt.setAcidityPercent(acidity);
        return receipt;
    }

    private static BusinessEventByEntity event(UUID tourId, String type, Instant at) {
        BusinessEventByEntity event = new BusinessEventByEntity();
        event.setKey(new BusinessEventByEntity.Key(tourId, at, UUID.randomUUID()));
        event.setEntityId(tourId);
        event.setEventType(type);
        return event;
    }
}
