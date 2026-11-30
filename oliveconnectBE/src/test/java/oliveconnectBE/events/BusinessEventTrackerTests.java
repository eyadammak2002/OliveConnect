package oliveconnectBE.events;

import oliveconnectBE.dao.IncidentRepository;
import oliveconnectBE.dao.ReceiptByTourRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestKey;
import oliveconnectBE.entities.Incident;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.IncidentPriority;
import oliveconnectBE.entities.enums.IncidentStatus;
import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.NotificationPriority;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.service.impl.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests du suivi des changements d'état (exigence 13.G) : chaque transition ou modification significative
 * produit une notification persistante au responsable de collecte, sans doublon pour une même action.
 */
class BusinessEventTrackerTests {

    private final UUID leaderId = UUID.randomUUID();
    private final UUID tourId = UUID.randomUUID();
    private final UUID orchardId = UUID.randomUUID();

    private ActionScope scope;
    private NotificationService notifications;
    private BusinessEventStore store;
    private IncidentRepository incidents;
    private ReceiptByTourRepository receipts;
    private TourAllRepository toursAll;
    private BusinessEventTracker tracker;
    private ActionScopeFlusher flusher;

    @BeforeEach
    void setUp() {
        scope = new ActionScope();
        notifications = mock(NotificationService.class);
        store = mock(BusinessEventStore.class);
        incidents = mock(IncidentRepository.class);
        receipts = mock(ReceiptByTourRepository.class);
        toursAll = mock(TourAllRepository.class);
        BusinessEventDispatcher dispatcher = new BusinessEventDispatcher(store, notifications);
        BusinessEventPublisher publisher = new BusinessEventPublisher(scope, dispatcher, mock(UserRepository.class));
        tracker = new BusinessEventTracker(publisher, incidents, receipts, toursAll);
        flusher = new ActionScopeFlusher(scope, dispatcher, notifications);
        actAs(Role.TEAM_LEADER);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    // ------------------------------------------------------------------------------------------- tournées

    @Test
    void g1_tourFromPlannedToInProgressNotifiesCollectionManager() {
        tracker.tourSaved(tour(TourStatus.PLANNED), tour(TourStatus.IN_PROGRESS));

        String message = cmMessage("TOUR_STARTED");
        assertTrue(message.contains("a démarré"));
        verify(notifications).notifyRoles(argThat(r -> r.contains(Role.LOGISTICS_MANAGER) && !r.contains(Role.ADMIN)),
                anyString(), anyString(), eq("TOUR_STARTED"), eq(tourId), any(), any(), any());
    }

    @Test
    void g2_tourFromInProgressToCompletedNotifiesCollectionManagerWithFullSummary() {
        Tour before = tour(TourStatus.IN_PROGRESS);
        before.getStops().get(0).setHarvestedQuantity(100.0);
        Tour after = tour(TourStatus.COMPLETED);
        after.getStops().forEach(s -> s.setStatus(HarvestRequestStatus.COMPLETED));
        after.setHarvestedQuantityKg(300);
        Incident incident = new Incident();
        incident.setTourId(tourId);
        when(incidents.findByScope(Incident.SCOPE)).thenReturn(List.of(incident));

        tracker.tourSaved(before, after);

        String bilan = cmMessage("TOUR_COMPLETED");
        assertTrue(bilan.contains("#" + tourId.toString().substring(0, 8).toUpperCase()), bilan);
        assertTrue(bilan.contains("2/2 verger(s) terminé(s)"), bilan);
        assertTrue(bilan.contains("300 kg récoltés"), bilan);
        assertTrue(bilan.contains("1 incident(s)"), bilan);
        assertTrue(bilan.contains("Hichem Gharbi"), bilan);
        assertTrue(bilan.contains("Pressoir Sfax Sud"), bilan);
        assertTrue(bilan.contains("en attente de réception"), bilan);
        verify(notifications).notifyUser(eq(leaderId), anyString(), anyString(), eq("TOUR_COMPLETED"), eq(tourId), any(), any(), any());
    }

    @Test
    void g3_plannedTourModificationNotifiesCollectionManager() {
        actAs(Role.COLLECTION_MANAGER);
        Tour before = tour(TourStatus.PLANNED);
        Tour after = tour(TourStatus.PLANNED);
        after.setScheduledDate(before.getScheduledDate().plusSeconds(86_400));
        after.getStops().add(stop("Ferme Bir Ali", 2600.0, null, HarvestRequestStatus.SCHEDULED));

        tracker.tourSaved(before, after);

        // Un changement de date est un report de livraison.
        String message = cmMessage("TOUR_RESCHEDULED");
        assertTrue(message.contains("date"), message);
        assertTrue(message.contains("Ferme Bir Ali"), message);
    }

    @Test
    void g3b_plannedTourOrchardAddedWithoutDateChangeIsAnUpdate() {
        actAs(Role.COLLECTION_MANAGER);
        Tour after = tour(TourStatus.PLANNED);
        after.getStops().add(stop("Ferme Bir Ali", 2600.0, null, HarvestRequestStatus.SCHEDULED));

        tracker.tourSaved(tour(TourStatus.PLANNED), after);

        assertTrue(cmMessage("TOUR_UPDATED").contains("verger(s) ajouté(s) : Ferme Bir Ali"));
    }

    @Test
    void g4_newHarvestedQuantityOnRunningTourNotifiesCollectionManager() {
        Tour before = tour(TourStatus.IN_PROGRESS);
        before.getStops().get(0).setHarvestedQuantity(100.0);
        Tour after = tour(TourStatus.IN_PROGRESS);
        after.getStops().get(0).setHarvestedQuantity(250.0);

        tracker.tourSaved(before, after);

        String message = cmMessage("HARVEST_QUANTITY_UPDATED");
        assertTrue(message.contains("100 kg → 250 kg"), message);
        assertTrue(message.contains("récolte partielle"), message);
    }

    @Test
    void g5_orchardCompletedNotifiesCollectionManager() {
        Tour before = tour(TourStatus.IN_PROGRESS);
        Tour after = tour(TourStatus.IN_PROGRESS);
        after.getStops().get(0).setHarvestedQuantity(4100.0);
        after.getStops().get(0).setStatus(HarvestRequestStatus.COMPLETED);

        tracker.tourSaved(before, after);

        String message = cmMessage("ORCHARD_HARVEST_COMPLETED");
        assertTrue(message.contains("Verger Sakiet Nord"), message);
        assertTrue(message.contains("1/2 verger(s) terminé(s)"), message);
    }

    // ------------------------------------------------------------------------------------------- incidents

    @Test
    void g6_incidentCreationNotifiesCollectionManager() {
        tracker.incidentSaved(null, incident(IncidentStatus.OPEN, "Panne d’équipement"));

        assertTrue(cmMessage("INCIDENT_REPORTED").contains("Panne"));
        // Incident de matériel : la logistique est aussi prévenue.
        verify(notifications).notifyRoles(argThat(r -> r.contains(Role.LOGISTICS_MANAGER)), anyString(), anyString(),
                eq("INCIDENT_REPORTED"), any(), any(), any(), any());
    }

    @Test
    void g7_incidentStatusChangeNotifiesCollectionManagerAndConcernedActors() {
        actAs(Role.COLLECTION_MANAGER);
        Incident before = incident(IncidentStatus.OPEN, "Pluie");
        Incident after = before.copy();
        after.setStatus(IncidentStatus.RESOLVED);
        after.setResolutionNote("Bâches installées");

        tracker.incidentSaved(before, after);

        String message = cmMessage("INCIDENT_RESOLVED");
        assertTrue(message.contains("Ouvert → Résolu"), message);
        verify(notifications).notifyUser(eq(before.getReportedBy()), anyString(), anyString(), eq("INCIDENT_RESOLVED"), any(), any(), any(), any());
        verify(notifications).notifyUser(eq(before.getFarmerId()), anyString(), anyString(), eq("INCIDENT_RESOLVED"), any(), any(), any(), any());
    }

    // ------------------------------------------------------------------------------------------- réception

    @Test
    void g8_deliveryReceptionNotifiesCollectionManager() {
        actAs(Role.MILL_MANAGER);
        tracker.receiptRecorded(receipt(true));

        String message = cmMessage("RECEIPT_RECORDED");
        assertTrue(message.contains("4 200 kg") || message.contains("4 200 kg") || message.contains("4 200 kg"), message);
        assertTrue(message.contains("qualité bonne"), message);
        assertTrue(message.contains("tournée est clôturée"), message);
    }

    // ------------------------------------------------------------------------------------------- ressources

    @Test
    void g10_resourceOfActiveTourBecomingUnavailableNotifiesCollectionManager() {
        actAs(Role.LOGISTICS_MANAGER);
        UUID tractorId = UUID.randomUUID();
        TourAll planned = new TourAll();
        planned.setKey(new TourAllKey("ALL", Instant.now().plusSeconds(3600), tourId));
        planned.setStatus(TourStatus.PLANNED);
        planned.setTeamLeaderName("Hichem Gharbi");
        planned.setAssignedResources(List.of(new ResourceSnapshot(tractorId, "Tracteur 01", ResourceCategory.TRACTOR)));
        when(toursAll.findByScope("ALL")).thenReturn(List.of(planned));

        tracker.resourceSaved(tractor(tractorId, Resource.STATUS_AVAILABLE), tractor(tractorId, Resource.STATUS_MAINTENANCE));

        String message = cmMessage("RESOURCE_UNAVAILABLE");
        assertTrue(message.contains("en maintenance"), message);
        assertTrue(message.contains("Hichem Gharbi"), message);
    }

    @Test
    void resourceNotUsedByActiveTourIsHistorizedWithoutNotification() {
        actAs(Role.LOGISTICS_MANAGER);
        when(toursAll.findByScope("ALL")).thenReturn(List.of());
        UUID id = UUID.randomUUID();

        tracker.resourceSaved(tractor(id, Resource.STATUS_AVAILABLE), tractor(id, Resource.STATUS_MAINTENANCE));

        verify(store).save(argThat(e -> "RESOURCE_UNAVAILABLE".equals(e.getEventType())));
        verify(notifications, never()).notifyRoles(anySet(), anyString(), anyString(), anyString(), any(), any(), any(), any());
    }

    // ------------------------------------------------------------------------------------------- demandes

    @Test
    void g11_dataChangeWithoutStatusChangeNotifiesCollectionManager() {
        actAs(Role.FARMER);
        HarvestRequest before = request(HarvestRequestStatus.PENDING);
        HarvestRequest after = request(HarvestRequestStatus.PENDING);
        after.setKey(before.getKey());
        after.setEstimatedQuantityKg(3500);
        after.setPreferredDate(before.getPreferredDate().plusDays(2));

        tracker.requestSaved(before, after);

        String message = cmMessage("HARVEST_REQUEST_UPDATED");
        assertTrue(message.contains("quantité"), message);
        assertTrue(message.contains("date souhaitée"), message);
    }

    @Test
    void urgentRequestCreationNotifiesCollectionManagerWithFarmerOrchardAndReason() {
        actAs(Role.FARMER);
        HarvestRequest created = request(HarvestRequestStatus.PENDING);
        created.setRequestType(HarvestRequestType.URGENT);
        created.setUrgencyReason("Fruits très mûrs");

        tracker.requestSaved(null, created);

        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(notifications).notifyRoles(argThat(r -> r.contains(Role.COLLECTION_MANAGER)), title.capture(),
                message.capture(), eq("HARVEST_REQUEST_CREATED"), eq(created.getKey().getId()), any(), any(), any());
        assertEquals("Demande de récolte URGENTE", title.getValue());
        assertTrue(message.getValue().contains("Amira Ben Salem"));
        assertTrue(message.getValue().contains("Verger Nord"));
        assertTrue(message.getValue().contains("Fruits très mûrs"));
    }

    @Test
    void savingWithoutAnyRelevantChangeProducesNothing() {
        HarvestRequest before = request(HarvestRequestStatus.APPROVED);
        HarvestRequest after = request(HarvestRequestStatus.APPROVED);
        after.setKey(before.getKey());
        after.setFarmerName("Nom corrigé"); // champ dénormalisé, non significatif

        tracker.requestSaved(before, after);

        verify(store, never()).save(any());
        verify(notifications, never()).notifyRoles(anySet(), anyString(), anyString(), anyString(), any(), any(), any(), any());
    }

    // ------------------------------------------------------------------------------------------- anti-doublon

    @Test
    void g12_oneActionProducesOneNotificationForCollectionManager() {
        // Démarrage d'une tournée : la tournée et ses deux demandes changent d'état dans la même action.
        scope.begin();
        tracker.tourSaved(tour(TourStatus.PLANNED), tour(TourStatus.IN_PROGRESS));
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        tracker.requestSaved(scheduled(first, TourStatus.PLANNED), scheduled(first, TourStatus.IN_PROGRESS));
        tracker.requestSaved(scheduled(second, TourStatus.PLANNED), scheduled(second, TourStatus.IN_PROGRESS));
        tracker.tourSaved(tour(TourStatus.PLANNED), tour(TourStatus.IN_PROGRESS)); // écriture répétée
        flusher.complete(true);

        verify(notifications, times(1)).notifyRoles(argThat(r -> r.contains(Role.COLLECTION_MANAGER)),
                anyString(), anyString(), anyString(), any(), any(), any(), any());
        verify(notifications).notifyRoles(anySet(), anyString(), anyString(), eq("TOUR_STARTED"), eq(tourId), any(), any(), any());
        // Toutes les transitions restent historisées (1 tournée + 2 demandes).
        verify(store, times(3)).save(any());
    }

    @Test
    void receptionClosingTheTourIsNotifiedOnceToCollectionManager() {
        actAs(Role.MILL_MANAGER);
        scope.begin();
        tracker.receiptRecorded(receipt(true));
        Tour completed = tour(TourStatus.COMPLETED);
        completed.getStops().forEach(s -> s.setStatus(HarvestRequestStatus.COMPLETED));
        tracker.tourSaved(tour(TourStatus.IN_PROGRESS), completed);
        flusher.complete(true);

        verify(notifications, times(1)).notifyRoles(argThat(r -> r.contains(Role.COLLECTION_MANAGER)),
                anyString(), anyString(), anyString(), any(), any(), any(), any());
        // La clôture reste notifiée à la logistique et à l'administrateur.
        verify(notifications).notifyRoles(argThat(r -> !r.contains(Role.COLLECTION_MANAGER) && r.contains(Role.LOGISTICS_MANAGER)),
                anyString(), anyString(), eq("TOUR_COMPLETED"), eq(tourId), any(), any(), any());
    }

    @Test
    void failedActionEmitsNothing() {
        scope.begin();
        tracker.tourSaved(tour(TourStatus.PLANNED), tour(TourStatus.IN_PROGRESS));
        flusher.complete(false);

        verify(store, never()).save(any());
        verify(notifications, never()).notifyRoles(anySet(), anyString(), anyString(), anyString(), any(), any(), any(), any());
    }

    @Test
    void changesWithoutConnectedUserAreIgnored() {
        SecurityContextHolder.clearContext(); // migration ou initialisation au démarrage

        tracker.tourSaved(tour(TourStatus.PLANNED), tour(TourStatus.IN_PROGRESS));

        verify(store, never()).save(any());
    }

    // ------------------------------------------------------------------------------------------- responsable pressoir

    @Test
    void millManagerReceivesEveryDeliveryTransition() {
        actAs(Role.COLLECTION_MANAGER);
        tracker.tourSaved(null, tour(TourStatus.PLANNED));                          // livraison planifiée
        Tour later = tour(TourStatus.PLANNED);
        later.setScheduledDate(later.getScheduledDate().plusSeconds(2 * 86_400));
        tracker.tourSaved(tour(TourStatus.PLANNED), later);                         // livraison reportée
        actAs(Role.TEAM_LEADER);
        tracker.tourSaved(tour(TourStatus.PLANNED), tour(TourStatus.IN_PROGRESS));  // départ
        Tour done = tour(TourStatus.COMPLETED);
        done.getStops().forEach(st -> st.setStatus(HarvestRequestStatus.COMPLETED));
        tracker.tourSaved(tour(TourStatus.IN_PROGRESS), done);                      // en route vers le pressoir
        actAs(Role.COLLECTION_MANAGER);
        tracker.tourSaved(tour(TourStatus.PLANNED), tour(TourStatus.CANCELLED));    // annulation

        for (String type : List.of("TOUR_PLANNED", "TOUR_RESCHEDULED", "TOUR_STARTED", "TOUR_COMPLETED", "TOUR_CANCELLED")) {
            verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.MILL_MANAGER)
                            && r.contains(Role.COLLECTION_MANAGER)), anyString(), anyString(), eq(type), eq(tourId),
                    eq("TOUR"), eq(tourId), any());
        }
    }

    @Test
    void millManagerIsInformedOfAnnouncedQuantityChanges() {
        Tour before = tour(TourStatus.IN_PROGRESS);
        Tour after = tour(TourStatus.IN_PROGRESS);
        after.getStops().get(1).setHarvestedQuantity(1800.0);

        tracker.tourSaved(before, after);

        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.MILL_MANAGER)), anyString(),
                anyString(), eq("HARVEST_QUANTITY_UPDATED"), eq(tourId), eq("ORCHARD"), any(), any());
    }

    @Test
    void resourceOnlyChangeOnTourDoesNotConcernTheMill() {
        actAs(Role.COLLECTION_MANAGER);
        Tour after = tour(TourStatus.PLANNED);
        after.getAssignedResources().add(new ResourceSnapshot(UUID.randomUUID(), "Benne B-02", ResourceCategory.BENNE));

        tracker.tourSaved(tour(TourStatus.PLANNED), after);

        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.COLLECTION_MANAGER)
                && !r.contains(Role.MILL_MANAGER)), anyString(), anyString(), eq("TOUR_RESOURCES_CHANGED"), any(), any(), any(), any());
    }

    @Test
    void receptionValidationNotifiesCollectionTeamLeaderAndFarmers() {
        actAs(Role.MILL_MANAGER);
        UUID farmer = UUID.randomUUID();
        oliveconnectBE.entities.ReceiptByTour before = receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.RECEIVED, 4200);
        oliveconnectBE.entities.ReceiptByTour after = receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.VALIDATED, 4200);

        tracker.receiptChanged(before, after, context(farmer));

        String message = cmMessage("RECEIPT_VALIDATED");
        assertTrue(message.contains("Réceptionnée → Validée"), message);
        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.MILL_MANAGER)), anyString(), anyString(),
                eq("RECEIPT_VALIDATED"), eq(tourId), eq("RECEIPT"), eq(after.getKey().getReceiptId()), any());
        verify(notifications).notifyUser(eq(leaderId), anyString(), anyString(), eq("RECEIPT_VALIDATED"), eq(tourId), any(), any(), any());
        verify(notifications).notifyUser(eq(farmer), anyString(), anyString(), eq("RECEIPT_VALIDATED"), eq(tourId), any(), any(), any());
    }

    @Test
    void receptionRefusalCarriesTheReason() {
        actAs(Role.MILL_MANAGER);
        oliveconnectBE.entities.ReceiptByTour after = receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.REFUSED, 4200);
        after.setStatusReason("Olives fermentées");

        tracker.receiptChanged(receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.RECEIVED, 4200), after, context(null));

        assertTrue(cmMessage("RECEIPT_REFUSED").contains("Olives fermentées"));
    }

    @Test
    void receptionClosureIsNotified() {
        actAs(Role.MILL_MANAGER);
        tracker.receiptChanged(receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.VALIDATED, 4200),
                receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.CLOSED, 4200), context(null));

        assertTrue(cmMessage("RECEIPT_CLOSED").contains("Validée → Clôturée"));
    }

    @Test
    void receivedQuantityCorrectionWithoutStatusChangeIsNotified() {
        actAs(Role.MILL_MANAGER);
        oliveconnectBE.entities.ReceiptByTour after = receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.VALIDATED, 4350);
        after.setAcidityPercent(0.8);

        tracker.receiptChanged(receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.VALIDATED, 4200), after, context(null));

        String message = cmMessage("RECEIPT_UPDATED");
        assertTrue(message.contains("poids"), message);
        assertTrue(message.contains("acidité"), message);
    }

    @Test
    void unchangedReceptionProducesNothing() {
        actAs(Role.MILL_MANAGER);
        tracker.receiptChanged(receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.VALIDATED, 4200),
                receiptRow(oliveconnectBE.entities.enums.ReceiptStatus.VALIDATED, 4200), context(null));

        verify(store, never()).save(any());
    }

    @Test
    void millCapacityChangeNotifiesCollectionAndMillManagers() {
        actAs(Role.ADMIN);
        oliveconnectBE.entities.Mill before = mill(9000, true);
        oliveconnectBE.entities.Mill after = mill(6500, true);

        tracker.millSaved(before, after);

        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.MILL_MANAGER)
                        && r.contains(Role.COLLECTION_MANAGER)), anyString(), anyString(), eq("MILL_CAPACITY_UPDATED"),
                eq(after.getId()), eq("MILL"), eq(after.getId()), any());
    }

    @Test
    void millAvailabilityChangeIsNotified() {
        actAs(Role.MILL_MANAGER);
        tracker.millSaved(mill(9000, true), mill(9000, false));

        assertTrue(cmMessage("MILL_STATUS_CHANGED").contains("hors service"));
    }

    @Test
    void deliveryIncidentIsSentToTheMill() {
        actAs(Role.MILL_MANAGER);
        tracker.incidentSaved(null, incident(IncidentStatus.OPEN, "Olives abîmées à l'arrivée"));

        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.MILL_MANAGER)), anyString(),
                anyString(), eq("INCIDENT_REPORTED"), any(), eq("INCIDENT"), any(), any());
    }

    // ------------------------------------------------------------------------------------------- Forward / Backward

    @Test
    void rejectionIsBackwardAndCarriesReasonTransitionAndRejectingActor() {
        actAs(Role.COLLECTION_MANAGER);
        HarvestRequest before = request(HarvestRequestStatus.PENDING);
        HarvestRequest after = request(HarvestRequestStatus.CANCELLED);
        after.setKey(before.getKey());
        after.setRejectionReason("Verger inaccessible après les pluies");

        tracker.requestSaved(before, after);

        NotificationDetails details = cmDetails("HARVEST_REQUEST_REJECTED");
        assertEquals("PENDING", details.previousStatus());
        assertEquals("CANCELLED", details.newStatus());
        assertEquals("Verger inaccessible après les pluies", details.reason());
        assertNotNull(details.senderId(), "l'acteur qui a refusé est l'expéditeur");
        assertEquals(NotificationDirection.BACKWARD, NotificationCatalog.of("HARVEST_REQUEST_REJECTED").direction());
    }

    @Test
    void urgentRequestIsNotifiedWithUrgentPriority() {
        actAs(Role.FARMER);
        HarvestRequest created = request(HarvestRequestStatus.PENDING);
        created.setRequestType(HarvestRequestType.URGENT);

        tracker.requestSaved(null, created);

        assertEquals(NotificationPriority.URGENT, cmDetails("HARVEST_REQUEST_CREATED").priority());
    }

    @Test
    void cancellingAScheduledRequestAlsoWarnsLogistics() {
        actAs(Role.FARMER);
        HarvestRequest before = scheduled(UUID.randomUUID(), TourStatus.PLANNED);
        HarvestRequest after = scheduled(before.getKey().getId(), TourStatus.PLANNED);
        after.setStatus(HarvestRequestStatus.CANCELLED);

        tracker.requestSaved(before, after);

        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.COLLECTION_MANAGER)
                        && r.contains(Role.LOGISTICS_MANAGER)), anyString(), anyString(),
                eq("HARVEST_REQUEST_CANCELLED"), any(), any(), any(), any());
    }

    @Test
    void reopeningAResolvedIncidentIsABackwardNotificationToItsAssignee() {
        actAs(Role.COLLECTION_MANAGER);
        UUID assignee = UUID.randomUUID();
        Incident before = incident(IncidentStatus.RESOLVED, "Pluie");
        before.setAssigneeId(assignee);
        Incident after = before.copy();
        after.setStatus(IncidentStatus.IN_PROGRESS);

        tracker.incidentSaved(before, after);

        verify(notifications).notifyUser(eq(assignee), eq("Incident rouvert"), anyString(), eq("INCIDENT_REOPENED"),
                any(), any(), any(), any());
        assertEquals(NotificationDirection.BACKWARD, NotificationCatalog.of("INCIDENT_REOPENED").direction());
    }

    @Test
    void highPriorityIncidentIsNotifiedAsUrgent() {
        tracker.incidentSaved(null, incident(IncidentStatus.OPEN, "Pluie"));

        assertEquals(NotificationPriority.URGENT, cmDetails("INCIDENT_REPORTED").priority());
    }

    @Test
    void unavailableResourceOfAPlannedTourWarnsLogisticsAndCollectionManager() {
        actAs(Role.ADMIN);
        UUID tractorId = UUID.randomUUID();
        TourAll planned = new TourAll();
        planned.setKey(new TourAllKey("ALL", Instant.now().plusSeconds(3600), tourId));
        planned.setStatus(TourStatus.PLANNED);
        planned.setAssignedResources(List.of(new ResourceSnapshot(tractorId, "Tracteur 01", ResourceCategory.TRACTOR)));
        when(toursAll.findByScope("ALL")).thenReturn(List.of(planned));

        tracker.resourceSaved(tractor(tractorId, Resource.STATUS_AVAILABLE), tractor(tractorId, Resource.STATUS_MAINTENANCE));

        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.COLLECTION_MANAGER)
                        && r.contains(Role.LOGISTICS_MANAGER)), anyString(), anyString(),
                eq("RESOURCE_UNAVAILABLE"), eq(tourId), any(), any(), any());
    }

    @Test
    void operationalTourEventsAreNotSentToTheAdministrator() {
        actAs(Role.COLLECTION_MANAGER);
        tracker.tourSaved(tour(TourStatus.PLANNED), tour(TourStatus.CANCELLED));

        verify(notifications).notifyRoles(argThat((Set<Role> r) -> !r.contains(Role.ADMIN)), anyString(), anyString(),
                eq("TOUR_CANCELLED"), eq(tourId), any(), any(), any());
    }

    // ------------------------------------------------------------------------------------------- outils

    /** Contexte (expéditeur, transition, motif, priorité) de la notification du type donné au responsable de collecte. */
    private NotificationDetails cmDetails(String type) {
        ArgumentCaptor<NotificationDetails> details = ArgumentCaptor.forClass(NotificationDetails.class);
        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.COLLECTION_MANAGER)), anyString(),
                anyString(), eq(type), any(), any(), any(), details.capture());
        return details.getValue();
    }

    /** Vérifie qu'une notification du type donné a été adressée au responsable de collecte et renvoie son texte. */
    private String cmMessage(String type) {
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(notifications).notifyRoles(argThat((Set<Role> r) -> r.contains(Role.COLLECTION_MANAGER)), anyString(),
                message.capture(), eq(type), any(), any(), any(), any());
        return message.getValue();
    }

    private void actAs(Role role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(), null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    private Tour tour(TourStatus status) {
        Tour tour = new Tour();
        tour.setId(tourId);
        tour.setStatus(status);
        tour.setScheduledDate(Instant.parse("2026-12-02T06:00:00Z"));
        tour.setTeamLeaderId(leaderId);
        tour.setTeamLeaderName("Hichem Gharbi");
        tour.setPressoirName("Pressoir Sfax Sud");
        List<TourStop> stops = new ArrayList<>();
        stops.add(stop("Verger Sakiet Nord", 4200.0, null, HarvestRequestStatus.SCHEDULED));
        stops.add(stop("Oliveraie Agareb Est", 5100.0, null, HarvestRequestStatus.SCHEDULED));
        stops.get(0).setRequestId(new UUID(1, 1));
        stops.get(1).setRequestId(new UUID(1, 2));
        tour.setStops(stops);
        tour.setAssignedResources(new ArrayList<>(List.of(
                new ResourceSnapshot(new UUID(2, 1), "Tracteur 01", ResourceCategory.TRACTOR))));
        return tour;
    }

    private static TourStop stop(String orchard, Double estimated, Double harvested, HarvestRequestStatus status) {
        return TourStop.builder().requestId(UUID.randomUUID()).orchardId(UUID.nameUUIDFromBytes(orchard.getBytes()))
                .orchardName(orchard).farmerName("Mohamed Ben Ali").estimatedQuantity(estimated)
                .harvestedQuantity(harvested).status(status).build();
    }

    private HarvestRequest request(HarvestRequestStatus status) {
        HarvestRequest request = new HarvestRequest();
        request.setKey(new HarvestRequestKey(UUID.randomUUID(), UUID.randomUUID()));
        request.setStatus(status);
        request.setRequestType(HarvestRequestType.PLANNED);
        request.setOrchardId(orchardId);
        request.setOrchardName("Verger Nord");
        request.setFarmerName("Amira Ben Salem");
        request.setEstimatedQuantityKg(3000);
        request.setPreferredDate(LocalDate.of(2026, 12, 10));
        return request;
    }

    private HarvestRequest scheduled(UUID requestId, TourStatus tourStatus) {
        HarvestRequest request = request(HarvestRequestStatus.SCHEDULED);
        request.setKey(new HarvestRequestKey(new UUID(3, 3), requestId));
        request.setTourId(tourId);
        request.setTourStatus(tourStatus);
        return request;
    }

    private Incident incident(IncidentStatus status, String type) {
        Incident incident = new Incident();
        incident.setKey(new Incident.Key(Incident.SCOPE, Instant.now(), UUID.randomUUID()));
        incident.setTourId(tourId);
        incident.setTourDate(Instant.parse("2026-12-02T06:00:00Z"));
        incident.setOrchardName("Verger Sakiet Nord");
        incident.setFarmerId(UUID.randomUUID());
        incident.setReportedBy(leaderId);
        incident.setReportedByName("Hichem Gharbi");
        incident.setType(type);
        incident.setPriority(IncidentPriority.HIGH);
        incident.setStatus(status);
        incident.setDescription("Crevaison de la benne B-01 sur la piste.");
        return incident;
    }

    private BusinessEventTracker.ReceiptInfo receipt(boolean closesTour) {
        return new BusinessEventTracker.ReceiptInfo(UUID.randomUUID(), UUID.randomUUID(), "Pressoir Sfax Sud", tourId,
                Instant.parse("2026-12-02T06:00:00Z"), "Hichem Gharbi", List.of(new UUID(1, 1)), 4200,
                ReceiptQuality.GOOD, 0.6, 9000.0, 4800.0, closesTour);
    }

    private oliveconnectBE.entities.ReceiptByTour receiptRow(oliveconnectBE.entities.enums.ReceiptStatus status, double kg) {
        oliveconnectBE.entities.ReceiptByTour row = new oliveconnectBE.entities.ReceiptByTour();
        row.setKey(new oliveconnectBE.entities.ReceiptByTourKey(tourId, Instant.parse("2026-12-02T15:00:00Z"), receiptId));
        row.setMillId(millId);
        row.setWeightKg(kg);
        row.setQuality(ReceiptQuality.GOOD);
        row.setAcidityPercent(0.6);
        row.setStatus(status);
        return row;
    }

    private final UUID receiptId = UUID.randomUUID();
    private final UUID millId = UUID.randomUUID();

    private BusinessEventTracker.ReceiptContext context(UUID farmer) {
        return new BusinessEventTracker.ReceiptContext(tourId, Instant.parse("2026-12-02T06:00:00Z"), leaderId,
                "Hichem Gharbi", farmer == null ? List.of() : List.of(farmer), List.of(new UUID(1, 1)), millId,
                "Pressoir Sfax Sud");
    }

    private oliveconnectBE.entities.Mill mill(double available, boolean active) {
        oliveconnectBE.entities.Mill mill = new oliveconnectBE.entities.Mill();
        mill.setId(millId);
        mill.setName("Pressoir Sfax Sud");
        mill.setDailyCapacityKg(12000);
        mill.setAvailableCapacityKg(available);
        mill.setActive(active);
        return mill;
    }

    private static Resource tractor(UUID id, String status) {
        Resource tractor = new Resource(ResourceCategory.TRACTOR, id);
        tractor.setNameOrMatricule("Tracteur 01");
        tractor.setStatus(status);
        return tractor;
    }
}
