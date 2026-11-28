package oliveconnectBE.service.impl;

import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.TourPlanningDtos.OptimizeRouteRequest;
import oliveconnectBE.dto.TourPlanningDtos.OptimizedRouteDTO;
import oliveconnectBE.dto.TourPlanningDtos.RouteStopDTO;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestKey;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.CAPACITY_TONS;
import static oliveconnectBE.entities.ResourceAttributes.DAILY_CAPACITY_KG;
import static oliveconnectBE.entities.ResourceAttributes.LATITUDE;
import static oliveconnectBE.entities.ResourceAttributes.LONGITUDE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TourPlanningServiceTests {

    private static final ZoneId ZONE = ZoneId.of("Africa/Tunis");

    @Mock private TourAllRepository tourAllRepository;
    @Mock private ResourceStore resources;
    @Mock private UserRepository userRepository;
    @Mock private HarvestRequestQueueRepository queueRepository;
    @Mock private HarvestRequestService harvestRequestService;
    @Mock private OrchardRepository orchardRepository;
    @Mock private WeatherServiceImpl weatherService;

    private TourPlanningServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TourPlanningServiceImpl(tourAllRepository, resources, userRepository, queueRepository,
                harvestRequestService, orchardRepository, weatherService, "Africa/Tunis", 50, 34.74, 10.76);
        when(queueRepository.findByScope("ALL")).thenReturn(List.of());
        when(weatherService.planningForecast(anyDouble(), anyDouble())).thenReturn(List.of());
        for (ResourceCategory category : ResourceCategory.values()) {
            when(resources.findAll(category, true)).thenReturn(List.of());
        }
    }

    @Test
    void haversineMatchesKnownDistance() {
        double sfaxToTunis = TourPlanningServiceImpl.haversineKm(34.7406, 10.7603, 36.8065, 10.1815);
        assertTrue(sfaxToTunis > 225 && sfaxToTunis < 245, "distance = " + sfaxToTunis);
    }

    @Test
    void optimizeRouteEndsAtPressoirWithShortestOrder() {
        Resource pressoir = pressoir(UUID.randomUUID(), 10000, 34.70, 10.71);
        when(resources.getOrThrow(eq(ResourceCategory.PRESSOIR), eq(pressoir.resourceId()), any())).thenReturn(pressoir);
        HarvestRequest near = request(34.80, 10.71);
        HarvestRequest far = request(35.30, 10.71);
        HarvestRequest middle = request(35.00, 10.71);
        for (HarvestRequest r : List.of(near, far, middle)) {
            when(harvestRequestService.getByRequestId(r.getKey().getId())).thenReturn(r);
        }

        OptimizedRouteDTO route = service.optimizeRoute(new OptimizeRouteRequest(
                List.of(near.getKey().getId(), far.getKey().getId(), middle.getKey().getId()), pressoir.resourceId()));

        assertEquals(List.of(far.getKey().getId(), middle.getKey().getId(), near.getKey().getId()),
                route.stops().stream().map(RouteStopDTO::requestId).toList());
        assertEquals(List.of(1, 2, 3), route.stops().stream().map(RouteStopDTO::stopOrder).toList());
        assertTrue(route.unlocatedRequestIds().isEmpty());
    }

    @Test
    void availabilityExcludesResourcesBookedThatDayAndComputesPressoirRemaining() {
        LocalDate day = LocalDate.now(ZONE).plusDays(3);
        Resource benne = resource(ResourceCategory.BENNE, "B-1");
        benne.putAttribute(CAPACITY_TONS, 4000);
        Resource tractor = resource(ResourceCategory.TRACTOR, "T-1");
        Resource pressoir = pressoir(UUID.randomUUID(), 10000, 34.70, 10.71);
        User leaderA = leader("Ali");
        User leaderB = leader("Sami");
        when(resources.findAll(ResourceCategory.BENNE, true)).thenReturn(List.of(benne));
        when(resources.findAll(ResourceCategory.TRACTOR, true)).thenReturn(List.of(tractor));
        when(resources.findAll(ResourceCategory.PRESSOIR, true)).thenReturn(List.of(pressoir));
        when(userRepository.findAll()).thenReturn(List.of(leaderA, leaderB));

        TourAll booked = new TourAll();
        booked.setKey(new TourAllKey(TourProjectionWriter.ALL_SCOPE, day.atTime(7, 0).atZone(ZONE).toInstant(), UUID.randomUUID()));
        booked.setStatus(TourStatus.PLANNED);
        booked.setTeamLeaderId(leaderA.getId());
        booked.setPressoirId(pressoir.resourceId());
        booked.setAssignedResources(List.of(TourPlanningServiceImpl.snapshot(benne)));
        booked.setStops(List.of(TourStop.builder().estimatedQuantity(2500d).build()));
        when(tourAllRepository.findByScopeBetween(eq(TourProjectionWriter.ALL_SCOPE), any(), any())).thenReturn(List.of(booked));

        TourPlanningServiceImpl.DayAvailability availability = service.availability(day, null);

        assertEquals(1, availability.summary().toursCount());
        assertEquals(0, availability.summary().availableBennesCount());
        assertEquals(1, availability.summary().availableTractorsCount());
        assertEquals(1, availability.summary().availableTeamLeadersCount());
        assertTrue(availability.summary().isBlocked(), "aucune benne libre => jour saturé");
        assertEquals(7500, availability.pressoirs().get(pressoir.resourceId()).remainingCapacityKg());

        // En modification, la tournée elle-même ne compte pas : ses ressources redeviennent libres.
        TourPlanningServiceImpl.DayAvailability editing = service.availability(day, booked.getKey().getTourId());
        assertFalse(editing.summary().isBlocked());
        assertEquals(10000, editing.pressoirs().get(pressoir.resourceId()).remainingCapacityKg());
    }

    @Test
    void pastDaysAreBlocked() {
        LocalDate yesterday = LocalDate.now(ZONE).minusDays(1);
        assertTrue(service.availability(yesterday, null).summary().isBlocked());
    }

    private static Resource resource(ResourceCategory category, String name) {
        Resource resource = new Resource(category, UUID.randomUUID());
        resource.setNameOrMatricule(name);
        resource.setStatus(Resource.STATUS_AVAILABLE);
        return resource;
    }

    private static Resource pressoir(UUID id, int capacity, double lat, double lng) {
        Resource pressoir = new Resource(ResourceCategory.PRESSOIR, id);
        pressoir.setNameOrMatricule("Pressoir test");
        pressoir.setStatus(Resource.STATUS_AVAILABLE);
        pressoir.putAttribute(DAILY_CAPACITY_KG, capacity);
        pressoir.putAttribute(LATITUDE, lat);
        pressoir.putAttribute(LONGITUDE, lng);
        return pressoir;
    }

    private static User leader(String name) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFullName(name);
        user.setRole(Role.TEAM_LEADER.name());
        user.setEnabled(true);
        return user;
    }

    private static HarvestRequest request(double lat, double lng) {
        HarvestRequest request = new HarvestRequest();
        request.setKey(new HarvestRequestKey(UUID.randomUUID(), UUID.randomUUID()));
        request.setOrchardId(UUID.randomUUID());
        request.setOrchardName("Verger " + lat);
        request.setEstimatedQuantityKg(1000);
        request.setLatitude(lat);
        request.setLongitude(lng);
        return request;
    }
}
