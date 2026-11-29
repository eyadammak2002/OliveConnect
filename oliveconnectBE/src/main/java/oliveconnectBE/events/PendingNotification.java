package oliveconnectBE.events;

import oliveconnectBE.entities.enums.Role;

import java.util.Set;
import java.util.UUID;

/**
 * Notification en attente de la fin de l'action (destinataire = un utilisateur ou un ensemble de rôles).
 * entityType / entityId désignent l'objet métier concerné (null pour les notifications sans objet suivi).
 */
public record PendingNotification(UUID userId, Set<Role> roles, String title, String message, String type,
                                  UUID referenceId, String entityType, UUID entityId) {
}
