package oliveconnectBE.service.impl;

import oliveconnectBE.events.BusinessEventTracker;

import oliveconnectBE.dao.HarvestRequestLookupRepository;
import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.TourRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.HarvestRequestSubmission;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.HarvestRequestQueueKey;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.service.impl.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HarvestRequestUrgentTests {

    @Mock private HarvestRequestRepository harvestRequestRepository;
    @Mock private HarvestRequestLookupRepository lookupRepository;
    @Mock private HarvestRequestQueueRepository queueRepository;
    @Mock private OrchardRepository orchardRepository;
    @Mock private UserRepository userRepository;
    @Mock private TourRepository tourRepository;
    @Mock private TourProjectionWriter tourProjectionWriter;
    @Mock private NotificationService notificationService;
    @Mock private BusinessEventTracker tracker;
    @Mock private oliveconnectBE.dao.ReceiptByTourRepository receiptByTourRepository;

    private HarvestRequestServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new HarvestRequestServiceImpl(harvestRequestRepository, lookupRepository, queueRepository,
                orchardRepository, userRepository, tourRepository, tourProjectionWriter, notificationService, tracker,
                receiptByTourRepository);
    }

    @Test
    void urgentRequestCanBeCreatedWithoutPreferredDateAndSendsUrgentNotification() {
        UUID farmerId = UUID.randomUUID();
        UUID orchardId = UUID.randomUUID();
        Orchard orchard = new Orchard();
        orchard.setName("Verger Nord");
        User farmer = new User();
        farmer.setFullName("Amira Ben Salem");
        when(orchardRepository.findById(any())).thenReturn(Optional.of(orchard));
        when(userRepository.findById(farmerId)).thenReturn(Optional.of(farmer));
        when(harvestRequestRepository.save(any(HarvestRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        HarvestRequestResponse response = service.create(farmerId, new HarvestRequestSubmission(
                orchardId, HarvestRequestType.URGENT, null, null, 250, null, "Fruits très mûrs"));

        assertNull(response.preferredDate());
        assertEquals("Fruits très mûrs", response.urgencyReason());
        ArgumentCaptor<HarvestRequestQueue> queueRow = ArgumentCaptor.forClass(HarvestRequestQueue.class);
        verify(queueRepository).save(queueRow.capture());
        assertEquals("Fruits très mûrs", queueRow.getValue().getUrgencyReason());
        // La création est transmise au suivi des changements, qui notifie le responsable de collecte
        // (contenu du message vérifié dans BusinessEventTrackerTests).
        ArgumentCaptor<HarvestRequest> created = ArgumentCaptor.forClass(HarvestRequest.class);
        verify(tracker).requestSaved(isNull(), created.capture());
        assertEquals(response.id(), created.getValue().getKey().getId());
        assertEquals("Amira Ben Salem", created.getValue().getFarmerName());
        assertEquals("Verger Nord", created.getValue().getOrchardName());
        assertEquals("Fruits très mûrs", created.getValue().getUrgencyReason());
        verify(notificationService, never()).notifyRole(eq(Role.COLLECTION_MANAGER), any(), any(), any(), any());
    }

    @Test
    void urgentRequestRequiresNonBlankReason() {
        HarvestRequestSubmission request = new HarvestRequestSubmission(
                UUID.randomUUID(), HarvestRequestType.URGENT, null, null, 250, null, "   ");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.create(UUID.randomUUID(), request));

        assertEquals("Le motif est obligatoire pour une demande urgente.", exception.getMessage());
    }

    @Test
    void queueSortsUrgentBeforePlannedRequests() {
        UUID farmerId = UUID.randomUUID();
        UUID orchardId = UUID.randomUUID();
        Orchard orchard = new Orchard();
        orchard.setName("Verger Nord");
        when(orchardRepository.findById(any())).thenReturn(Optional.of(orchard));
        when(userRepository.findById(farmerId)).thenReturn(Optional.empty());
        when(queueRepository.findByScope("ALL")).thenReturn(List.of(
                queueRow(farmerId, orchardId, UUID.randomUUID(), HarvestRequestType.PLANNED),
                queueRow(farmerId, orchardId, UUID.randomUUID(), HarvestRequestType.URGENT)));

        List<HarvestRequestResponse> result = service.findQueue(null, null);

        assertEquals(HarvestRequestType.URGENT, result.get(0).requestType());
        assertEquals(HarvestRequestType.PLANNED, result.get(1).requestType());
    }

    private HarvestRequestQueue queueRow(UUID farmerId, UUID orchardId, UUID requestId, HarvestRequestType type) {
        HarvestRequestQueue row = new HarvestRequestQueue();
        row.setKey(new HarvestRequestQueueKey("ALL", Instant.now(), requestId));
        row.setFarmerId(farmerId);
        row.setOrchardId(orchardId);
        row.setRequestType(type);
        row.setStatus(HarvestRequestStatus.PENDING);
        row.setEstimatedQuantityKg(200);
        return row;
    }
}