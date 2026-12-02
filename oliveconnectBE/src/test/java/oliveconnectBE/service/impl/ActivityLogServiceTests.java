package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dto.ActivityLogDtos.ActivityLogResponse;
import oliveconnectBE.entities.BusinessEventByDay;
import oliveconnectBE.events.BusinessEventStore;
import oliveconnectBE.exception.InvalidStatsQueryException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ActivityLogServiceTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    @Mock private BusinessEventStore store;
    private ActivityLogService service;
    private final List<BusinessEventByDay> rows = new ArrayList<>();
    private final UUID admin = UUID.randomUUID();
    private final UUID manager = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ActivityLogService(store);
        // Le faux store filtre par jour comme les partitions journalières.
        lenient().when(store.between(any(), any(), anyInt())).thenAnswer(inv -> {
            LocalDate first = inv.getArgument(0);
            LocalDate last = inv.getArgument(1);
            return rows.stream().filter(r -> !r.getKey().getEventDay().isBefore(first) && !r.getKey().getEventDay().isAfter(last)).toList();
        });
        lenient().when(store.recent(1)).thenAnswer(inv -> rows.isEmpty() ? List.of() : List.of(rows.get(0)));
    }

    @Test
    void computesKpisCategoriesAndTopUsersFromRecordedEvents() {
        rows.add(event(TODAY, "HARVEST_REQUEST_APPROVED", manager, "COLLECTION_MANAGER", "Responsable", Map.of()));
        rows.add(event(TODAY, "TOUR_STOP_HARVESTED", manager, "COLLECTION_MANAGER", "Responsable", Map.of()));
        rows.add(event(TODAY.minusDays(1), "HARVEST_REQUEST_CANCELLED", admin, "ADMIN", "Admin", Map.of()));
        rows.add(event(TODAY.minusDays(2), "RECEIPT_RECORDED", null, "SYSTEM", null, Map.of()));
        rows.add(event(TODAY.minusDays(9), "AUTH_LOGIN", admin, "ADMIN", "Admin", Map.of()));   // période précédente

        ActivityLogResponse r = service.log("7d", null, null, null, null, null, null, null, 0, 20, TODAY);

        assertEquals(4, r.kpis().total());
        assertEquals(1L, r.kpis().previousTotal());
        assertEquals(300.0, r.kpis().totalVariation());
        assertEquals(2, r.kpis().activeUsers());                      // le système n'est pas un utilisateur
        assertEquals(1, r.kpis().important());                        // annulation
        assertEquals(List.of("REQUESTS", "HARVESTS", "RECEPTIONS"), r.categories().stream().map(c -> c.key()).toList());
        assertEquals(manager, r.topUsers().get(0).actorId());
        assertEquals(2, r.topUsers().get(0).count());
        assertEquals(7, r.timeline().size());
        assertEquals(4, r.timeline().stream().mapToLong(p -> p.count()).sum());
        assertEquals("Système", r.events().items().stream().filter(e -> e.actorId() == null).findFirst().orElseThrow().actorName());
    }

    @Test
    void filtersAndPaginatesTheListOnly() {
        for (int i = 0; i < 25; i++) rows.add(event(TODAY, "RESOURCE_UPDATED", manager, "LOGISTICS_MANAGER", "Logisticien", Map.of()));
        rows.add(event(TODAY, "ACCOUNT_ROLE_CHANGED", admin, "ADMIN", "Admin", Map.of()));

        ActivityLogResponse page2 = service.log("7d", null, null, "RESOURCES", null, null, null, null, 1, 10, TODAY);
        assertEquals(25, page2.events().total());
        assertEquals(10, page2.events().items().size());
        assertEquals(26, page2.kpis().total());                       // les indicateurs portent sur la période

        ActivityLogResponse importantOnly = service.log("7d", null, null, null, null, null, true, null, 0, 20, TODAY);
        assertEquals(1, importantOnly.events().total());
        assertEquals("ACCOUNTS", importantOnly.events().items().get(0).category());

        ActivityLogResponse search = service.log("7d", null, null, null, null, "ADMIN", null, "role", 0, 20, TODAY);
        assertEquals(1, search.events().total());
    }

    @Test
    void neverExposesSensitiveMetadata() {
        rows.add(event(TODAY, "ACCOUNT_CREATED", admin, "ADMIN", "Admin", Map.of("role", "FARMER", "passwordHash", "x", "token", "y")));

        ActivityLogResponse r = service.log("7d", null, null, null, null, null, null, null, 0, 20, TODAY);

        assertEquals(Map.of("role", "FARMER"), r.events().items().get(0).metadata());
    }

    @Test
    void emptyPeriodAndInvalidParameters() {
        ActivityLogResponse r = service.log("30d", null, null, null, null, null, null, null, 0, 20, TODAY);
        assertEquals(0, r.kpis().total());
        assertEquals(0.0, r.kpis().totalVariation());
        assertNull(r.kpis().lastActivityAt());
        assertTrue(r.categories().isEmpty());
        assertFalse(r.period().truncated());
        assertThrows(InvalidStatsQueryException.class, () -> service.log("2y", null, null, null, null, null, null, null, 0, 20, TODAY));
        assertThrows(InvalidStatsQueryException.class, () -> service.log("custom", "2026-11-10", "2026-11-01", null, null, null, null, null, 0, 20, TODAY));
        assertThrows(InvalidStatsQueryException.class, () -> service.log("7d", null, null, null, null, null, null, null, 0, 0, TODAY));
    }

    private static BusinessEventByDay event(LocalDate day, String type, UUID actor, String role, String name, Map<String, String> meta) {
        BusinessEventByDay row = new BusinessEventByDay();
        row.setKey(new BusinessEventByDay.Key(day, day.atTime(10, 0).atZone(ResourceTime.ZONE).toInstant(), UUID.randomUUID()));
        row.setEventType(type);
        row.setActorId(actor);
        row.setActorRole(role);
        row.setActorName(name);
        row.setTitle(type.equals("ACCOUNT_ROLE_CHANGED") ? "Rôle modifié" : "Événement " + type);
        row.setDescription("Détail");
        row.setMetadata(new java.util.HashMap<>(meta));
        return row;
    }
}
