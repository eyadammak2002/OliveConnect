package oliveconnectBE.service.impl;

import oliveconnectBE.dao.NotificationRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.NotificationPageResponse;
import oliveconnectBE.dto.NotificationResponse;
import oliveconnectBE.entities.Notification;
import oliveconnectBE.entities.NotificationKey;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.events.ActionScope;
import oliveconnectBE.events.NotificationCatalog;
import oliveconnectBE.events.NotificationDetails;
import oliveconnectBE.events.NotificationRoutes;
import oliveconnectBE.events.PendingNotification;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.monitoring.OliveConnectBusinessMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Point central des notifications : création (différée jusqu'à la réussite de l'action), choix des destinataires,
 * enrichissement Forward / Backward via {@link NotificationCatalog}, persistance, envoi temps réel et consultation.
 * <p>Toutes les lectures et écritures passent par la partition de l'utilisateur connecté : un utilisateur ne peut
 * jamais consulter, modifier ou supprimer la notification d'un autre.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ActionScope scope;
    private final OliveConnectBusinessMetrics businessMetrics;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               SimpMessagingTemplate messagingTemplate,
                               ActionScope scope,
                               OliveConnectBusinessMetrics businessMetrics) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
        this.scope = scope;
        this.businessMetrics = businessMetrics;
    }

    // =====================================================================================  consultation

    public List<NotificationResponse> findForUser(UUID userId) {
        return mine(userId).stream().map(this::toResponse).toList();
    }

    /**
     * Notifications de l'utilisateur, triées de la plus récente à la plus ancienne, filtrées et paginées.
     *
     * @param read      true / false pour ne garder que les lues / non lues, null pour toutes
     * @param types     types séparés par des virgules ; un élément finissant par « _ » est un préfixe (ex. TOUR_)
     * @param direction FORWARD / BACKWARD, null pour les deux
     */
    public NotificationPageResponse page(UUID userId, Boolean read, String types, NotificationDirection direction,
                                         int page, int size) {
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        int safePage = Math.max(0, page);
        List<Notification> all = mine(userId);
        List<Notification> matching = all.stream()
                .filter(n -> read == null || n.isRead() == read)
                .filter(typeFilter(types))
                .filter(n -> direction == null || directionOf(n) == direction)
                .toList();
        int totalPages = (int) Math.ceil(matching.size() / (double) safeSize);
        List<NotificationResponse> items = matching.stream()
                .skip((long) safePage * safeSize)
                .limit(safeSize)
                .map(this::toResponse)
                .toList();
        long unread = all.stream().filter(n -> !n.isRead()).count();
        return new NotificationPageResponse(items, safePage, safeSize, matching.size(), totalPages, unread);
    }

    public NotificationResponse findOne(UUID userId, UUID notificationId) {
        return toResponse(owned(userId, notificationId, mine(userId)));
    }

    public long unreadCount(UUID userId) {
        return mine(userId).stream().filter(notification -> !notification.isRead()).count();
    }

    public long markAllRead(UUID userId) {
        Instant now = Instant.now();
        List<Notification> unread = mine(userId).stream()
                .filter(notification -> !notification.isRead())
                .toList();
        unread.forEach(notification -> {
            notification.setRead(true);
            notification.setReadAt(now);
        });
        if (!unread.isEmpty()) {
            notificationRepository.saveAll(unread);
        }
        return unread.size();
    }

    /** Marque une notification comme lue (clic) et renvoie le nombre de notifications encore non lues. */
    public long markRead(UUID userId, UUID notificationId) {
        List<Notification> mine = mine(userId);
        Notification target = owned(userId, notificationId, mine);
        if (!target.isRead()) {
            target.setRead(true);
            target.setReadAt(Instant.now());
            notificationRepository.save(target);
        }
        return mine.stream().filter(n -> !n.isRead()).count();
    }

    /** Supprime une notification de l'utilisateur et renvoie le nombre de notifications encore non lues. */
    public long delete(UUID userId, UUID notificationId) {
        List<Notification> mine = mine(userId);
        Notification target = owned(userId, notificationId, mine);
        notificationRepository.delete(target);
        return mine.stream().filter(n -> n != target && !n.isRead()).count();
    }

    // =====================================================================================  création

    /** Notifie tous les utilisateurs actifs d'un rôle (ex. COLLECTION_MANAGER, MILL_MANAGER, ADMIN). */
    public void notifyRole(Role role, String title, String message, String type, UUID referenceId) {
        notifyRoles(Set.of(role), title, message, type, referenceId);
    }

    public void notifyRole(Role role, String title, String message, String type, UUID referenceId,
                           NotificationDetails details) {
        notifyRoles(Set.of(role), title, message, type, referenceId, null, null, details);
    }

    public void notifyRoles(Set<Role> roles, String title, String message, String type, UUID referenceId) {
        notifyRoles(roles, title, message, type, referenceId, null, null);
    }

    public void notifyRoles(Set<Role> roles, String title, String message, String type, UUID referenceId,
                            String entityType, UUID entityId) {
        notifyRoles(roles, title, message, type, referenceId, entityType, entityId, NotificationDetails.NONE);
    }

    /**
     * Notifie les utilisateurs actifs de plusieurs rôles. Pendant une action utilisateur, l'envoi est différé
     * à la fin de l'action (et annulé si elle échoue) ; sinon il est immédiat.
     */
    public void notifyRoles(Set<Role> roles, String title, String message, String type, UUID referenceId,
                            String entityType, UUID entityId, NotificationDetails details) {
        if (roles == null || roles.isEmpty()) return;
        queueOrDeliver(new PendingNotification(null, Set.copyOf(roles), title, message, type, referenceId,
                entityType, entityId, details));
    }

    public void notifyUser(UUID userId, String title, String message, String type, UUID referenceId) {
        notifyUser(userId, title, message, type, referenceId, null, null);
    }

    public void notifyUser(UUID userId, String title, String message, String type, UUID referenceId,
                           NotificationDetails details) {
        notifyUser(userId, title, message, type, referenceId, null, null, details);
    }

    public void notifyUser(UUID userId, String title, String message, String type, UUID referenceId,
                           String entityType, UUID entityId) {
        notifyUser(userId, title, message, type, referenceId, entityType, entityId, NotificationDetails.NONE);
    }

    /**
     * Notifie un utilisateur. Ne lève jamais d'exception : un échec de notification
     * ne doit pas annuler l'action métier qui l'a déclenchée.
     */
    public void notifyUser(UUID userId, String title, String message, String type, UUID referenceId,
                           String entityType, UUID entityId, NotificationDetails details) {
        if (userId == null) {
            log.warn("Notification « {} » ignorée : destinataire inconnu (référence {}).", type, referenceId);
            return;
        }
        queueOrDeliver(new PendingNotification(userId, null, title, message, type, referenceId, entityType, entityId,
                details));
    }

    private void queueOrDeliver(PendingNotification pending) {
        // L'expéditeur est l'utilisateur qui réalise l'action, capturé tant que sa requête est en cours.
        PendingNotification withSender = pending.details().senderId() != null ? pending
                : pending.withDetails(pending.details().withSender(currentUserId(), pending.details().senderName()));
        if (scope.isActive()) {
            scope.addNotification(withSender);
        } else {
            deliver(List.of(withSender));
        }
    }

    /**
     * Livre des notifications. Les rôles sont résolus en utilisateurs actifs (une seule lecture des comptes).
     * Un même destinataire ne reçoit qu'une notification par couple (type, référence) : les doublons sont fusionnés
     * (le premier texte est gardé, les détails manquants sont complétés). L'auteur de l'action n'est jamais notifié
     * de sa propre action, et un compte inexistant ou désactivé ne reçoit rien.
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

        Map<String, Recipient> recipients = new LinkedHashMap<>();
        for (PendingNotification p : pending) {
            Set<UUID> ids = new LinkedHashSet<>();
            if (p.userId() != null) ids.add(p.userId());
            if (p.roles() != null) {
                for (Role role : p.roles()) ids.addAll(usersByRole.getOrDefault(role.name(), List.of()));
            }
            for (UUID userId : ids) {
                if (userId.equals(p.details().senderId())) continue;
                if (!users.isEmpty()) {
                    User user = users.get(userId);
                    if (user == null || !user.isEnabled()) {
                        log.debug("Notification « {} » ignorée : compte {} inexistant ou désactivé.", p.type(), userId);
                        continue;
                    }
                }
                String key = userId + "|" + p.type() + "|" + p.referenceId();
                Recipient existing = recipients.get(key);
                recipients.put(key, existing == null ? new Recipient(userId, p)
                        : new Recipient(userId, existing.pending().withDetails(
                                existing.pending().details().mergedWith(p.details()))));
            }
        }
        for (Recipient recipient : recipients.values()) {
            User user = users.get(recipient.userId());
            send(recipient.userId(), user == null ? null : user.getRole(), recipient.pending(), users);
        }
    }

    private record Recipient(UUID userId, PendingNotification pending) { }

    private void send(UUID userId, String role, PendingNotification p, Map<UUID, User> users) {
        Notification saved;
        try {
            NotificationCatalog.Definition definition = NotificationCatalog.of(p.type());
            NotificationDetails d = p.details();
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
            notification.setSenderId(d.senderId());
            notification.setSenderName(d.senderName() != null ? d.senderName() : senderName(d.senderId(), users));
            notification.setDirection(d.direction() != null ? d.direction() : definition.direction());
            notification.setPriority(d.priority() != null ? d.priority() : definition.priority());
            notification.setAction(definition.action());
            notification.setPreviousStatus(d.previousStatus());
            notification.setNewStatus(d.newStatus() != null ? d.newStatus() : definition.newStatus());
            notification.setReason(d.reason());
            notification.setExpectedAction(d.expectedAction() != null ? d.expectedAction()
                    : definition.expectedActionFor(role));
            notification.setRead(false);
            saved = notificationRepository.save(notification);
            businessMetrics.notificationPersisted();
        } catch (RuntimeException ex) {
            businessMetrics.notificationPersistenceFailed();
            log.error("Notification « {} » non enregistrée pour l'utilisateur {}.", p.type(), userId, ex);
            return;
        }
        try {
            messagingTemplate.convertAndSendToUser(userId.toString(), "/queue/notifications", toResponse(saved));
            businessMetrics.notificationPublished();
        } catch (RuntimeException ex) {
            businessMetrics.notificationPublishFailed();
            // La notification reste en base : elle apparaîtra au prochain chargement de l'historique.
            log.warn("Envoi temps réel de la notification « {} » impossible pour l'utilisateur {} : {}",
                    p.type(), userId, ex.getMessage());
        }
    }

    // =====================================================================================  utilitaires

    /** Notifications de l'utilisateur (sa partition uniquement), de la plus récente à la plus ancienne. */
    private List<Notification> mine(UUID userId) {
        return notificationRepository.findByUserId(userId).stream()
                .sorted(Comparator.comparing((Notification n) -> n.getKey().getCreatedAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private static Notification owned(UUID userId, UUID notificationId, List<Notification> mine) {
        return mine.stream()
                .filter(n -> notificationId.equals(n.getKey().getId()) && userId.equals(n.getKey().getUserId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Notification introuvable."));
    }

    private static Predicate<Notification> typeFilter(String types) {
        if (types == null || types.isBlank()) return n -> true;
        List<String> wanted = Arrays.stream(types.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        return n -> {
            String type = n.getType() == null ? "" : n.getType();
            return wanted.stream().anyMatch(w -> w.endsWith("_") ? type.startsWith(w) : type.equals(w));
        };
    }

    private static NotificationDirection directionOf(Notification n) {
        if (n.getDirection() != null) return n.getDirection();
        return NotificationCatalog.of(n.getType()).direction();
    }

    private static String senderName(UUID senderId, Map<UUID, User> users) {
        if (senderId == null) return null;
        User sender = users.get(senderId);
        return sender == null ? null : sender.getFullName();
    }

    private static UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return null;
        try {
            return UUID.fromString(auth.getName());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private NotificationResponse toResponse(Notification notification) {
        NotificationKey key = notification.getKey();
        NotificationCatalog.Definition definition = NotificationCatalog.of(notification.getType());
        // Notifications antérieures au sens / à la priorité : valeurs déduites du catalogue.
        return new NotificationResponse(key.getId(), key.getUserId(), notification.getTitle(),
                notification.getMessage(), notification.getType(), notification.getReferenceId(),
                notification.isRead(), key.getCreatedAt(), notification.getTargetRoute(),
                notification.getEntityType(), notification.getEntityId(),
                notification.getSenderId(), notification.getSenderName(),
                notification.getDirection() != null ? notification.getDirection() : definition.direction(),
                notification.getPriority() != null ? notification.getPriority() : definition.priority(),
                notification.getAction() != null ? notification.getAction() : definition.action(),
                notification.getPreviousStatus(), notification.getNewStatus(), notification.getReason(),
                notification.getExpectedAction(), notification.getReadAt());
    }
}
