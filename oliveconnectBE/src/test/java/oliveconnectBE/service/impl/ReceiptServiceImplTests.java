package oliveconnectBE.service.impl;

import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dao.ReceiptByTourRepository;
import oliveconnectBE.dto.ReceivableTourResponse;
import oliveconnectBE.dto.TourResponse;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.mapper.ReceiptMapper;
import oliveconnectBE.service.interfaces.TourService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.CAPACITY_TONS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReceiptServiceImplTests {

    @Mock private MillRepository millRepository;
    @Mock private ReceiptByMillDayRepository byMillDayRepository;
    @Mock private ReceiptByTourRepository byTourRepository;
    @Mock private ReceiptMapper mapper;
    @Mock private TourService tourService;
    @Mock private ResourceStore resources;
    @Mock private PressoirLinkService pressoirLinks;
    @Mock private NotificationService notifications;

    private ReceiptServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReceiptServiceImpl(millRepository, byMillDayRepository, byTourRepository,
                mapper, tourService, resources, pressoirLinks, notifications);
    }

    @Test
    void receivableTourLoadsBenneByCategoryAndMapsCapacityAttribute() {
        UUID tourId = UUID.randomUUID();
        UUID benneId = UUID.randomUUID();
        Resource benne = benne(benneId, "B-1");
        benne.putAttribute(CAPACITY_TONS, 2500);
        when(tourService.findAll()).thenReturn(List.of(tour(tourId, List.of(benneId))));
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of());
        when(resources.getOrThrow(eq(ResourceCategory.BENNE), eq(benneId), anyString())).thenReturn(benne);

        ReceivableTourResponse result = service.findReceivableTours().get(0);

        assertEquals(1, result.bennes().size());
        assertEquals("B-1", result.bennes().get(0).reference());
        assertEquals(2500d, result.bennes().get(0).capacity());
        verify(resources).getOrThrow(eq(ResourceCategory.BENNE), eq(benneId), anyString());
    }

    @Test
    void missingOrInvalidCapacityIsReturnedAsNullWithoutDroppingBenne() {
        UUID tourId = UUID.randomUUID();
        UUID missingCapacityId = UUID.randomUUID();
        UUID invalidCapacityId = UUID.randomUUID();
        Resource missingCapacity = benne(missingCapacityId, "B-2");
        Resource invalidCapacity = benne(invalidCapacityId, "B-3");
        invalidCapacity.putAttribute(CAPACITY_TONS, "not-a-number");
        when(tourService.findAll()).thenReturn(
                List.of(tour(tourId, List.of(missingCapacityId, invalidCapacityId))));
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of());
        when(resources.getOrThrow(eq(ResourceCategory.BENNE), eq(missingCapacityId), anyString()))
                .thenReturn(missingCapacity);
        when(resources.getOrThrow(eq(ResourceCategory.BENNE), eq(invalidCapacityId), anyString()))
                .thenReturn(invalidCapacity);

        ReceivableTourResponse result = service.findReceivableTours().get(0);

        assertEquals(2, result.bennes().size());
        assertNull(result.bennes().get(0).capacity());
        assertNull(result.bennes().get(1).capacity());
    }

    @Test
    void missingBenneIsSkippedAndDoesNotAbortReceivableTours() {
        UUID tourId = UUID.randomUUID();
        UUID missingBenneId = UUID.randomUUID();
        when(tourService.findAll()).thenReturn(List.of(tour(tourId, List.of(missingBenneId))));
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of());
        when(resources.getOrThrow(eq(ResourceCategory.BENNE), eq(missingBenneId), anyString()))
                .thenThrow(new ResourceNotFoundException("Benne introuvable"));

        ReceivableTourResponse result = service.findReceivableTours().get(0);

        assertEquals(0, result.bennes().size());
    }

    private static Resource benne(UUID id, String reference) {
        Resource resource = new Resource(ResourceCategory.BENNE, id);
        resource.setNameOrMatricule(reference);
        return resource;
    }

    private static TourResponse tour(UUID tourId, List<UUID> benneIds) {
        return new TourResponse(tourId, Instant.now(), TourStatus.IN_PROGRESS, null, null, null,
                List.of(), List.of(), null, List.of(), benneIds, List.of(), List.of(), null, null,
                List.of(), List.of(), null, null, null, null, null);
    }
}
