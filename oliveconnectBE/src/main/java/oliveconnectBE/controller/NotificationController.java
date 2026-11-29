package oliveconnectBE.controller;

import oliveconnectBE.dto.NotificationResponse;
import oliveconnectBE.service.impl.NotificationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications/me")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<NotificationResponse> findMine(Authentication authentication) {
        return notificationService.findForUser(userId(authentication));
    }

    @GetMapping("/unread-count")
    public long unreadCount(Authentication authentication) {
        return notificationService.unreadCount(userId(authentication));
    }

    /** Clic sur une notification : la marque comme lue et renvoie le nombre de non lues restantes. */
    @PatchMapping("/{id}/read")
    public long markRead(@org.springframework.web.bind.annotation.PathVariable UUID id, Authentication authentication) {
        return notificationService.markRead(userId(authentication), id);
    }

    @PatchMapping("/read-all")
    public long markAllRead(Authentication authentication) {
        return notificationService.markAllRead(userId(authentication));
    }

    private UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}