package oliveconnectBE.dto;

import java.util.List;

/**
 * Page de notifications de l'utilisateur connecté (tri par date décroissante).
 * {@code totalItems} compte les notifications correspondant aux filtres ; {@code unreadCount} toutes ses non lues.
 */
public record NotificationPageResponse(
        List<NotificationResponse> items,
        int page,
        int size,
        long totalItems,
        int totalPages,
        long unreadCount) { }
