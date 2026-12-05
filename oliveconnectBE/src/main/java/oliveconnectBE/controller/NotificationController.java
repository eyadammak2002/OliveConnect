package oliveconnectBE.controller;

import oliveconnectBE.dto.NotificationPageResponse;
import oliveconnectBE.dto.NotificationResponse;
import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.service.impl.NotificationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Notifications de l'utilisateur connecté. Le destinataire est toujours déduit du jeton : aucun identifiant
 * d'utilisateur n'est accepté depuis le client, et chaque opération ne voit que les notifications de cet utilisateur.
 * <p>Les routes {@code /me…} restent celles du flux temps réel (cloche, tableaux de bord) ; les autres forment
 * l'API paginée et filtrable.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    // ------------------------------------------------------------------ API paginée

    /**
     * GET /api/notifications?page=0&size=20&read=false&type=TOUR_,INCIDENT_&direction=BACKWARD
     * (tri par date décroissante ; {@code type} accepte des types exacts ou des préfixes terminés par « _ »).
     */
    @GetMapping
    public NotificationPageResponse page(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) Boolean read,
                                         @RequestParam(required = false) String type,
                                         @RequestParam(required = false) NotificationDirection direction,
                                         Authentication authentication) {
        return notificationService.page(userId(authentication), read, type, direction, page, size);
    }

    @GetMapping("/unread")
    public NotificationPageResponse unread(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(required = false) String type,
                                           @RequestParam(required = false) NotificationDirection direction,
                                           Authentication authentication) {
        return notificationService.page(userId(authentication), false, type, direction, page, size);
    }

    @GetMapping("/unread-count")
    public long unreadCount(Authentication authentication) {
        return notificationService.unreadCount(userId(authentication));
    }

    @GetMapping("/{id}")
    public NotificationResponse findOne(@PathVariable UUID id, Authentication authentication) {
        return notificationService.findOne(userId(authentication), id);
    }

    /** Marque une notification comme lue et renvoie le nombre de non lues restantes. */
    @PatchMapping("/{id}/read")
    public long markRead(@PathVariable UUID id, Authentication authentication) {
        return notificationService.markRead(userId(authentication), id);
    }

    /** Marque toutes les notifications comme lues et renvoie le nombre de notifications modifiées. */
    @PatchMapping("/read-all")
    public long markAllRead(Authentication authentication) {
        return notificationService.markAllRead(userId(authentication));
    }

    /** Supprime une notification et renvoie le nombre de non lues restantes. */
    @DeleteMapping("/{id}")
    public long delete(@PathVariable UUID id, Authentication authentication) {
        return notificationService.delete(userId(authentication), id);
    }

    // ------------------------------------------------------------------ flux de la cloche (inchangé)

    @GetMapping("/me")
    public List<NotificationResponse> findMine(Authentication authentication) {
        return notificationService.findForUser(userId(authentication));
    }

    @GetMapping("/me/unread-count")
    public long myUnreadCount(Authentication authentication) {
        return notificationService.unreadCount(userId(authentication));
    }

    @PatchMapping("/me/{id}/read")
    public long markMineRead(@PathVariable UUID id, Authentication authentication) {
        return notificationService.markRead(userId(authentication), id);
    }

    @PatchMapping("/me/read-all")
    public long markAllMineRead(Authentication authentication) {
        return notificationService.markAllRead(userId(authentication));
    }

    private UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
