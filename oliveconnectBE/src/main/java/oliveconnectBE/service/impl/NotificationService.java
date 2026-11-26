package oliveconnectBE.service.impl;

import oliveconnectBE.dao.NotificationRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.NotificationResponse;
import oliveconnectBE.entities.Notification;
import oliveconnectBE.entities.NotificationKey;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.Role;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               SimpMessagingTemplate messagingTemplate) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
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

    public void notifyRole(Role role, String title, String message, String type, UUID referenceId) {
        userRepository.findAll().stream()
                .filter(User::isEnabled)
                .filter(user -> role.name().equals(user.getRole()))
                .forEach(user -> notifyUser(user.getId(), title, message, type, referenceId));
    }

    public void notifyUser(UUID userId, String title, String message, String type, UUID referenceId) {
        Instant createdAt = Instant.now();
        Notification notification = new Notification();
        notification.setKey(new NotificationKey(userId, createdAt, UUID.randomUUID()));
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setType(type);
        notification.setReferenceId(referenceId);
        notification.setRead(false);

        Notification saved = notificationRepository.save(notification);
        messagingTemplate.convertAndSendToUser(userId.toString(), "/queue/notifications", toResponse(saved));
    }

    private NotificationResponse toResponse(Notification notification) {
        NotificationKey key = notification.getKey();
        return new NotificationResponse(key.getId(), key.getUserId(), notification.getTitle(),
                notification.getMessage(), notification.getType(), notification.getReferenceId(),
                notification.isRead(), key.getCreatedAt());
    }
}