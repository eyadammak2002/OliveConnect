package oliveconnectBE.service.impl;

import oliveconnectBE.dao.NotificationRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.NotificationPageResponse;
import oliveconnectBE.dto.NotificationResponse;
import oliveconnectBE.entities.Notification;
import oliveconnectBE.entities.NotificationKey;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.NotificationPriority;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.events.ActionScope;
import oliveconnectBE.events.ActionScopeFlusher;
import oliveconnectBE.events.BusinessEventDispatcher;
import oliveconnectBE.events.NotificationDetails;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.monitoring.OliveConnectBusinessMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Persistance, destinataires, redirection et lecture des notifications. */
class NotificationServiceTests {

    private NotificationRepository repository;
    private UserRepository users;
    private SimpMessagingTemplate websocket;
    private ActionScope scope;
    private NotificationService service;

    private final User millManager = user(Role.MILL_MANAGER, true);
    private final User collectionManager = user(Role.COLLECTION_MANAGER, true);
    private final User disabledMillManager = user(Role.MILL_MANAGER, false);
    private final UUID tourId = UUID.randomUUID();
    private final UUID receiptId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        repository = mock(NotificationRepository.class);
        users = mock(UserRepository.class);
        websocket = mock(SimpMessagingTemplate.class);
        scope = new ActionScope();
        service = new NotificationService(repository, users, websocket, scope, mock(OliveConnectBusinessMetrics.class));
        when(users.findAll()).thenReturn(List.of(millManager, collectionManager, disabledMillManager));
        when(repository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void notificationIsPersistedWithTargetRouteEntityAndRecipientSpecificLink() {
        service.notifyRoles(Set.of(Role.MILL_MANAGER, Role.COLLECTION_MANAGER), "Réception validée", "…",
                "RECEIPT_VALIDATED", tourId, "RECEIPT", receiptId);

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository, times(2)).save(saved.capture());
        Map<UUID, Notification> byUser = saved.getAllValues().stream()
                .collect(Collectors.toMap(n -> n.getKey().getUserId(), Function.identity()));
        Notification forMill = byUser.get(millManager.getId());
        assertEquals("/pressoirs?tour=" + tourId, forMill.getTargetRoute());
        assertEquals("RECEIPT", forMill.getEntityType());
        assertEquals(receiptId, forMill.getEntityId());
        assertFalse(forMill.isRead());
        assertTrue(byUser.containsKey(collectionManager.getId()));
        // Compte désactivé : jamais destinataire.
        assertFalse(byUser.containsKey(disabledMillManager.getId()));
        verify(websocket, times(2)).convertAndSendToUser(anyString(), eq("/queue/notifications"), any());
    }

    @Test
    void notificationsOfAnActionAreDeferredUntilSuccessAndDeduplicated() {
        scope.begin();
        service.notifyUser(millManager.getId(), "Livraison attendue", "…", "TOUR_PLANNED", tourId);
        service.notifyRoles(Set.of(Role.MILL_MANAGER), "Livraison attendue", "…", "TOUR_PLANNED", tourId);
        verify(repository, never()).save(any());

        service.deliver(scope.end());

        verify(repository, times(1)).save(any(Notification.class));
    }

    @Test
    void clickMarksOnlyThatNotificationAsReadAndReturnsRemainingUnread() {
        UUID userId = millManager.getId();
        Notification clicked = stored(userId, false);
        Notification other = stored(userId, false);
        Notification alreadyRead = stored(userId, true);
        when(repository.findByUserId(userId)).thenReturn(List.of(clicked, other, alreadyRead));

        long remaining = service.markRead(userId, clicked.getKey().getId());

        assertTrue(clicked.isRead());
        assertFalse(other.isRead());
        assertEquals(1, remaining);
        verify(repository).save(clicked);
    }

    @Test
    void userCannotMarkSomeoneElsesNotification() {
        when(repository.findByUserId(millManager.getId())).thenReturn(List.of(stored(millManager.getId(), false)));

        assertThrows(ResourceNotFoundException.class, () -> service.markRead(millManager.getId(), UUID.randomUUID()));
    }

    // ------------------------------------------------------------------ Forward / Backward

    @Test
    void backwardNotificationStoresDirectionPriorityTransitionReasonSenderAndExpectedAction() {
        User farmer = user(Role.FARMER, true);
        when(users.findAll()).thenReturn(List.of(farmer, collectionManager));

        service.notifyUser(farmer.getId(), "Demande de récolte refusée", "…", "HARVEST_REQUEST_REJECTED", tourId,
                NotificationDetails.transition("PENDING", "CANCELLED").withReason("Verger inaccessible")
                        .withSender(collectionManager.getId(), null));

        Notification saved = savedNotification();
        assertEquals(NotificationDirection.BACKWARD, saved.getDirection());
        assertEquals(NotificationPriority.HIGH, saved.getPriority());
        assertEquals("PENDING", saved.getPreviousStatus());
        assertEquals("CANCELLED", saved.getNewStatus());
        assertEquals("Verger inaccessible", saved.getReason());
        assertEquals("Refus de la demande", saved.getAction());
        assertEquals(collectionManager.getId(), saved.getSenderId());
        assertEquals(collectionManager.getFullName(), saved.getSenderName(), "nom de l'expéditeur résolu");
        assertTrue(saved.getExpectedAction().startsWith("Consulter le motif"), saved.getExpectedAction());
        assertNull(saved.getReadAt());
    }

    @Test
    void forwardNotificationUsesCatalogDefaultsAndRoleSpecificExpectedAction() {
        service.notifyRole(Role.MILL_MANAGER, "Tournée terminée", "…", "TOUR_COMPLETED", tourId);

        Notification saved = savedNotification();
        assertEquals(NotificationDirection.FORWARD, saved.getDirection());
        assertEquals(NotificationPriority.NORMAL, saved.getPriority());
        assertEquals("COMPLETED", saved.getNewStatus());
        assertEquals("Enregistrer la réception de la livraison.", saved.getExpectedAction());
    }

    @Test
    void actorIsNeverNotifiedOfHisOwnAction() {
        UUID actor = collectionManager.getId();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor.toString(),
                null, List.of(new SimpleGrantedAuthority("ROLE_COLLECTION_MANAGER"))));
        try {
            service.notifyRoles(Set.of(Role.COLLECTION_MANAGER, Role.MILL_MANAGER), "Demande validée", "…",
                    "HARVEST_REQUEST_APPROVED", tourId);
        } finally {
            SecurityContextHolder.clearContext();
        }

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository, times(1)).save(saved.capture());
        assertEquals(millManager.getId(), saved.getValue().getKey().getUserId());
        assertEquals(actor, saved.getValue().getSenderId());
    }

    @Test
    void disabledOrUnknownRecipientReceivesNothing() {
        service.notifyUser(disabledMillManager.getId(), "Tournée planifiée", "…", "TOUR_PLANNED", tourId);
        service.notifyUser(UUID.randomUUID(), "Tournée planifiée", "…", "TOUR_PLANNED", tourId);
        service.notifyUser(null, "Tournée planifiée", "…", "TOUR_PLANNED", tourId);

        verify(repository, never()).save(any());
    }

    @Test
    void duplicatesOfOneActionAreMergedKeepingTheFirstTextAndCompletingDetails() {
        scope.begin();
        service.notifyUser(millManager.getId(), "Texte direct", "…", "RECEIPT_REFUSED", tourId);
        service.notifyRoles(Set.of(Role.MILL_MANAGER), "Texte du suivi", "…", "RECEIPT_REFUSED", tourId, "RECEIPT",
                tourId, NotificationDetails.transition("RECEIVED", "REFUSED").withReason("Olives abîmées"));

        service.deliver(scope.end());

        Notification saved = savedNotification();
        assertEquals("Texte direct", saved.getTitle());
        assertEquals("RECEIVED", saved.getPreviousStatus());
        assertEquals("Olives abîmées", saved.getReason());
    }

    @Test
    void failedActionCreatesNoNotification() {
        ActionScopeFlusher flusher = new ActionScopeFlusher(scope, mock(BusinessEventDispatcher.class), service);
        scope.begin();
        service.notifyRole(Role.MILL_MANAGER, "Livraison attendue", "…", "TOUR_PLANNED", tourId);

        flusher.complete(false);

        verify(repository, never()).save(any());
        assertFalse(scope.isActive());
    }

    // ------------------------------------------------------------------ consultation

    @Test
    void pageIsSortedNewestFirstFilteredAndPaginated() {
        UUID userId = millManager.getId();
        Notification oldBackward = stored(userId, false, "RECEIPT_REFUSED", Instant.parse("2026-11-01T08:00:00Z"));
        Notification newForward = stored(userId, false, "TOUR_PLANNED", Instant.parse("2026-11-03T08:00:00Z"));
        Notification readForward = stored(userId, true, "TOUR_STARTED", Instant.parse("2026-11-02T08:00:00Z"));
        when(repository.findByUserId(userId)).thenReturn(List.of(oldBackward, readForward, newForward));

        NotificationPageResponse all = service.page(userId, null, null, null, 0, 2);
        assertEquals(3, all.totalItems());
        assertEquals(2, all.totalPages());
        assertEquals(2, all.unreadCount());
        assertEquals(List.of(newForward.getKey().getId(), readForward.getKey().getId()),
                all.items().stream().map(NotificationResponse::id).toList());

        assertEquals(List.of(oldBackward.getKey().getId()),
                service.page(userId, null, null, NotificationDirection.BACKWARD, 0, 20).items().stream()
                        .map(NotificationResponse::id).toList());
        assertEquals(2, service.page(userId, false, null, null, 0, 20).totalItems());
        assertEquals(2, service.page(userId, null, "TOUR_", null, 0, 20).totalItems());
        assertEquals(1, service.page(userId, null, "TOUR_PLANNED", null, 0, 20).totalItems());
        // Notification antérieure aux nouvelles colonnes : sens et priorité déduits du catalogue.
        assertEquals(NotificationDirection.BACKWARD,
                service.findOne(userId, oldBackward.getKey().getId()).direction());
    }

    @Test
    void userWithoutNotificationsGetsAnEmptyPage() {
        when(repository.findByUserId(any())).thenReturn(List.of());

        NotificationPageResponse page = service.page(UUID.randomUUID(), null, null, null, 0, 20);

        assertTrue(page.items().isEmpty());
        assertEquals(0, page.totalItems());
        assertEquals(0, page.totalPages());
        assertEquals(0, page.unreadCount());
    }

    @Test
    void userCannotReadOrDeleteSomeoneElsesNotification() {
        UUID owner = millManager.getId();
        UUID intruder = collectionManager.getId();
        Notification mine = stored(owner, false);
        when(repository.findByUserId(owner)).thenReturn(List.of(mine));
        when(repository.findByUserId(intruder)).thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.findOne(intruder, mine.getKey().getId()));
        assertThrows(ResourceNotFoundException.class, () -> service.delete(intruder, mine.getKey().getId()));
        verify(repository, never()).delete(any(Notification.class));
    }

    @Test
    void ownerCanDeleteANotificationAndGetsRemainingUnread() {
        UUID owner = millManager.getId();
        Notification deleted = stored(owner, false);
        Notification other = stored(owner, false);
        when(repository.findByUserId(owner)).thenReturn(List.of(deleted, other));

        long remaining = service.delete(owner, deleted.getKey().getId());

        verify(repository).delete(deleted);
        assertEquals(1, remaining);
    }

    @Test
    void readingRecordsTheReadDate() {
        UUID userId = millManager.getId();
        Notification first = stored(userId, false);
        Notification second = stored(userId, false);
        when(repository.findByUserId(userId)).thenReturn(List.of(first, second));

        service.markRead(userId, first.getKey().getId());
        assertNotNull(first.getReadAt());

        assertEquals(1, service.markAllRead(userId));
        assertTrue(second.isRead());
        assertNotNull(second.getReadAt());
    }

    private Notification savedNotification() {
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(saved.capture());
        return saved.getValue();
    }

    private static Notification stored(UUID userId, boolean read, String type, Instant createdAt) {
        Notification n = new Notification();
        n.setKey(new NotificationKey(userId, createdAt, UUID.randomUUID()));
        n.setType(type);
        n.setRead(read);
        return n;
    }

    private static User user(Role role, boolean enabled) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setRole(role.name());
        user.setEnabled(enabled);
        user.setFullName(role.name());
        return user;
    }

    private static Notification stored(UUID userId, boolean read) {
        Notification n = new Notification();
        n.setKey(new NotificationKey(userId, Instant.now(), UUID.randomUUID()));
        n.setType("TOUR_PLANNED");
        n.setRead(read);
        return n;
    }
}
