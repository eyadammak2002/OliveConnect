package oliveconnectBE.service.impl;

import oliveconnectBE.dao.NotificationRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.NotificationResponse;
import oliveconnectBE.entities.Notification;
import oliveconnectBE.entities.NotificationKey;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.events.ActionScope;
import oliveconnectBE.events.NotificationRoutes;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.events.PendingNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ActionScope scope;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               SimpMessagingTemplate messagingTemplate,
                               ActionScope scope) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
        this.scope = scope;
    }

    public List<NotificationResponse> findForUser(UUID userId) {
        return notificationRepository.findByUserId(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    public long unreadCount(UUID userId) {
        return notificationRepository.findByUserId(userId).stream()
                .filter(notification -> !notification.isRead())
                .count();
    }

    public long markAllRead(UUID userId) {
        List<Notification> unread = notificationRepository.findByUserId(userId).stream()
                .filter(notification -> !notification.isRead())
                .toList();
        unread.forEach(notification -> notification.setRead(true));
        if (!unread.isEmpty()) {
            notificationRepository.saveAll(unread);
        }
        return unread.size();
    }

    /** Marque une notification comme lue (clic) et renvoie le nombre de notifications encore non lues. */
    public long markRead(UUID userId, UUID notificationId) {
        List<Notification> mine = notificationRepository.findByUserId(userId);
        Notification target = mine.stream()
                .filter(n -> notificationId.equals(n.getKey().getId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Notification introuvable."));
        if (!target.isRead()) {
            target.setRead(true);
            notificationRepository.save(target);
        }
        return mine.stream().filter(n -> !n.isRead()).count();
    }

    /** Notifie tous les utilisateurs actifs d'un rôle (ex. COLLECTION_MANAGER, MILL_MANAGER, ADMIN). */
    public void notifyRole(Role role, String title, String message, String type, UUID referenceId) {
        notifyRoles(Set.of(role), title, message, type, referenceId);
    }

    public void notifyRoles(Set<Role> roles, String title, String message, String type, UUID referenceId) {
        notifyRoles(roles, title, message, type, referenceId, null, null);
    }

    /**
     * Notifie les utilisateurs actifs de plusieurs rôles. Pendant une action utilisateur, l'envoi est différé
     * à la fin de l'action (et annulé si elle échoue) ; sinon il est immédiat.
     */
    public void notifyRoles(Set<Role> roles, String title, String message, String type, UUID referenceId,
                            String entityType, UUID entityId) {
        if (roles == null || roles.isEmpty()) return;
        queueOrDeliver(new PendingNotification(null, Set.copyOf(roles), title, message, type, referenceId,
                entityType, entityId));
    }

    public void notifyUser(UUID userId, String title, String message, String type, UUID referenceId) {
        notifyUser(userId, title, message, type, referenceId, null, null);
    }

    /**
     * Notifie un utilisateur. Ne lève jamais d'exception : un échec de notification
     * ne doit pas annuler l'action métier qui l'a déclenchée.
     */
    public void notifyUser(UUID userId, String title, String message, String type, UUID referenceId,
                           String entityType, UUID entityId) {
        if (userId == null) {
            log.warn("Notification « {} » ignorée : destinataire inconnu (référence {}).", type, referenceId);
            return;
        }
        queueOrDeliver(new PendingNotification(userId, null, title, message, type, referenceId, entityType, entityId));
    }

    private void queueOrDeliver(PendingNotification pending) {
        if (scope.isActive()) {
            scope.addNotification(pending);
        } else {
            deliver(List.of(pending));
        }
    }

    /**
     * Livre des notifications : les rôles sont résolus en utilisateurs actifs (une seule lecture des comptes),
     * un même destinataire ne reçoit qu'une notification par couple (type, référence), et chaque notification
     * reçoit la page cible correspondant au rôle de son destinataire.
     */
    public void deliver(List<PendingNotification> pending) {
        if (pending == null || pending.isEmpty()) return;
        Map<UUID, User> users = Map.of();
        try {
            users = userRepository.findAll().stream()
                    .filter(user -> user.getId() != null)
                    .collect(Collectors.toMap(User::getId, user -> user, (a, b) -> a));
        } catch (RuntimeException ex) {
            log.error("Lecture des destinataires impossible : notifications par rôle non envoyées.", ex);
        }
        Map<String, List<UUID>> usersByRole = users.values().stream()
                .filter(User::isEnabled)
                .filter(user -> user.getRole() != null)
                .collect(Collectors.groupingBy(User::getRole, Collectors.mapping(User::getId, Collectors.toList())));
        Set<String> sent = new LinkedHashSet<>();
        for (PendingNotification p : pending) {
            List<UUID> recipients = new ArrayList<>();
            if (p.userId() != null) recipients.add(p.userId());
            if (p.roles() != null) {
                for (Role role : p.roles()) recipients.addAll(usersByRole.getOrDefault(role.name(), List.of()));
            }
            for (UUID userId : new LinkedHashSet<>(recipients)) {
                if (sent.add(userId + "|" + p.type() + "|" + p.referenceId())) {
                    User user = users.get(userId);
                    send(userId, user == null ? null : user.getRole(), p);
                }
            }
        }
    }

    private void send(UUID userId, String role, PendingNotification p) {
        Notification saved;
        try {
            Instant createdAt = Instant.now();
            Notification notification = new Notification();
            notification.setKey(new NotificationKey(userId, createdAt, UUID.randomUUID()));
            notification.setTitle(p.title());
            notification.setMessage(p.message());
            notification.setType(p.type());
            notification.setReferenceId(p.referenceId());
            notification.setEntityType(p.entityType());
            notification.setEntityId(p.entityId() != null ? p.entityId() : p.referenceId());
            notification.setTargetRoute(NotificationRoutes.route(p.type(), role, p.referenceId()));
            notification.setRead(false);
            saved = notificationRepository.save(notification);
        } catch (RuntimeException ex) {
            log.error("Notification « {} » non enregistrée pour l'utilisateur {}.", p.type(), userId, ex);
            return;
        }
        try {
            messagingTemplate.convertAndSendToUser(userId.toString(), "/queue/notifications", toResponse(saved));
        } catch (RuntimeException ex) {
            // La notification reste en base : elle apparaîtra au prochain chargement de l'historique.
            log.warn("Envoi temps réel de la notification « {} » impossible pour l'utilisateur {} : {}",
                    p.type(), userId, ex.getMessage());
        }
    }

    private NotificationResponse toResponse(Notification notification) {
        NotificationKey key = notification.getKey();
        return new NotificationResponse(key.getId(), key.getUserId(), notification.getTitle(),
                notification.getMessage(), notification.getType(), notification.getReferenceId(),
                notification.isRead(), key.getCreatedAt(), notification.getTargetRoute(),
                notification.getEntityType(), notification.getEntityId());
    }
}