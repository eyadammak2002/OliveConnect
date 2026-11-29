package oliveconnectBE.service.impl;

import oliveconnectBE.dao.NotificationRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.entities.Notification;
import oliveconnectBE.entities.NotificationKey;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.events.ActionScope;
import oliveconnectBE.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        service = new NotificationService(repository, users, websocket, scope);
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
