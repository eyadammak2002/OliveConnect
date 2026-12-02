package oliveconnectBE.service.impl;

import oliveconnectBE.events.BusinessEventTracker;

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
import static org.mockito.ArgumentMatchers.any;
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
    @Mock private BusinessEventTracker tracker;

    private ReceiptServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReceiptServiceImpl(millRepository, byMillDayRepository, byTourRepository,
                mapper, tourService, resources, pressoirLinks, notifications, tracker);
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

    /**
     * G.9 — La correction d'une réception n'est pas autorisée : une seconde réception de la même tournée
     * est refusée, sans écriture ni événement (donc sans notification parasite).
     */
    @Test
    void secondReceptionOfSameTourIsRefusedWithoutEventOrNotification() {
        UUID tourId = UUID.randomUUID();
        TourResponse completed = new TourResponse(tourId, Instant.now(), TourStatus.COMPLETED, UUID.randomUUID(),
                "Hichem", null, List.of(), List.of(), null, List.of(), List.of(), List.of(), List.of(),
                UUID.randomUUID(), "Pressoir Sfax Sud", List.of(), List.of(), null, 900, 900.0, null, null, null);
        when(tourService.findAll()).thenReturn(List.of(completed));
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of(new oliveconnectBE.entities.ReceiptByTour()));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> service.receiveTour(tourId,
                new oliveconnectBE.dto.PressoirDtos.PressoirReceptionRequest(950.0,
                        oliveconnectBE.entities.enums.ReceiptQuality.GOOD, null, null, null), UUID.randomUUID()));

        org.mockito.Mockito.verifyNoInteractions(tracker, notifications, byMillDayRepository);
    }

    // ------------------------------------------------------------------ cycle de vie d'une réception

    @Test
    void correctingTheReceivedWeightUpdatesBothTablesAdjustsCapacityAndIsTracked() {
        UUID tourId = UUID.randomUUID();
        oliveconnectBE.entities.ReceiptByTour row = receipt(tourId, oliveconnectBE.entities.enums.ReceiptStatus.RECEIVED, 4200);
        oliveconnectBE.entities.Mill mill = new oliveconnectBE.entities.Mill();
        mill.setId(row.getMillId());
        mill.setDailyCapacityKg(12000);
        mill.setAvailableCapacityKg(5000);
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of(row));
        when(millRepository.findById(row.getMillId())).thenReturn(java.util.Optional.of(mill));

        service.updateTourReceipt(tourId, update(oliveconnectBE.dto.PressoirDtos.ReceiptAction.UPDATE, 4500.0, null), UUID.randomUUID());

        assertEquals(4500, row.getWeightKg());
        assertEquals(4700, mill.getAvailableCapacityKg());        // 300 kg de plus consommés
        verify(byTourRepository).save(row);
        verify(byMillDayRepository).save(any(oliveconnectBE.entities.ReceiptByMillDay.class));
        verify(tracker).receiptChanged(org.mockito.ArgumentMatchers.<oliveconnectBE.entities.ReceiptByTour>argThat(b -> b.getWeightKg() == 4200),
                eq(row), any());
    }

    @Test
    void validationThenClosure() {
        UUID tourId = UUID.randomUUID();
        oliveconnectBE.entities.ReceiptByTour row = receipt(tourId, oliveconnectBE.entities.enums.ReceiptStatus.RECEIVED, 4200);
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of(row));

        service.updateTourReceipt(tourId, update(oliveconnectBE.dto.PressoirDtos.ReceiptAction.VALIDATE, null, null), UUID.randomUUID());
        assertEquals(oliveconnectBE.entities.enums.ReceiptStatus.VALIDATED, row.getStatus());

        service.updateTourReceipt(tourId, update(oliveconnectBE.dto.PressoirDtos.ReceiptAction.CLOSE, null, null), UUID.randomUUID());
        assertEquals(oliveconnectBE.entities.enums.ReceiptStatus.CLOSED, row.getStatus());
        verify(tracker, org.mockito.Mockito.times(2)).receiptChanged(any(), eq(row), any());
    }

    @Test
    void refusalRequiresAReason() {
        UUID tourId = UUID.randomUUID();
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of(
                receipt(tourId, oliveconnectBE.entities.enums.ReceiptStatus.RECEIVED, 4200)));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> service.updateTourReceipt(
                tourId, update(oliveconnectBE.dto.PressoirDtos.ReceiptAction.REFUSE, null, " "), UUID.randomUUID()));
        org.mockito.Mockito.verifyNoInteractions(tracker);
    }

    @Test
    void closingRequiresAValidationOrRefusal() {
        UUID tourId = UUID.randomUUID();
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of(
                receipt(tourId, oliveconnectBE.entities.enums.ReceiptStatus.RECEIVED, 4200)));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> service.updateTourReceipt(
                tourId, update(oliveconnectBE.dto.PressoirDtos.ReceiptAction.CLOSE, null, null), UUID.randomUUID()));
        verify(byTourRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void closedReceptionCanNoLongerBeChanged() {
        UUID tourId = UUID.randomUUID();
        when(byTourRepository.findByTour(tourId)).thenReturn(List.of(
                receipt(tourId, oliveconnectBE.entities.enums.ReceiptStatus.CLOSED, 4200)));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> service.updateTourReceipt(
                tourId, update(oliveconnectBE.dto.PressoirDtos.ReceiptAction.UPDATE, 4300.0, null), UUID.randomUUID()));
        org.mockito.Mockito.verifyNoInteractions(tracker);
    }

    private static oliveconnectBE.entities.ReceiptByTour receipt(UUID tourId, oliveconnectBE.entities.enums.ReceiptStatus status,
                                                                  double kg) {
        oliveconnectBE.entities.ReceiptByTour row = new oliveconnectBE.entities.ReceiptByTour();
        row.setKey(new oliveconnectBE.entities.ReceiptByTourKey(tourId, Instant.now(), UUID.randomUUID()));
        row.setMillId(UUID.randomUUID());
        row.setWeightKg(kg);
        row.setQuality(oliveconnectBE.entities.enums.ReceiptQuality.GOOD);
        row.setStatus(status);
        return row;
    }

    private static oliveconnectBE.dto.PressoirDtos.ReceiptUpdateRequest update(
            oliveconnectBE.dto.PressoirDtos.ReceiptAction action, Double weight, String reason) {
        return new oliveconnectBE.dto.PressoirDtos.ReceiptUpdateRequest(action, weight, null, null, null, reason);
    }

    private static TourResponse tour(UUID tourId, List<UUID> benneIds) {
        return new TourResponse(tourId, Instant.now(), TourStatus.IN_PROGRESS, null, null, null,
                List.of(), List.of(), null, List.of(), benneIds, List.of(), List.of(), null, null,
                List.of(), List.of(), null, null, null, null, null, null);
    }
}
