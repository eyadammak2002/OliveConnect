package oliveconnectBE.events;

import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.entities.User;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Point d'entrée des événements métier. Un événement n'est retenu que s'il a un acteur :
 * l'utilisateur connecté, ou une tâche système déclarée via {@link ActionScope#runAsSystem}.
 * Les migrations et initialisations de démarrage ne produisent donc ni historique ni notification.
 */
@Component
public class BusinessEventPublisher {

    public static final String SYSTEM_ROLE = "SYSTEM";

    private final ActionScope scope;
    private final BusinessEventDispatcher dispatcher;
    private final UserRepository users;

    public BusinessEventPublisher(ActionScope scope, BusinessEventDispatcher dispatcher, UserRepository users) {
        this.scope = scope;
        this.dispatcher = dispatcher;
        this.users = users;
    }

    /** true si les changements en cours doivent être suivis (évite de relire l'ancien état inutilement). */
    public boolean isTracking() {
        return scope.isSystem() || currentUserId() != null;
    }

    public UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return null;
        try {
            return UUID.fromString(auth.getName());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public String currentRole() {
        if (currentUserId() == null) return scope.isSystem() ? SYSTEM_ROLE : null;
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5))
                .findFirst()
                .orElse(null);
    }

    public void publish(BusinessEvent event) {
        if (event == null || !isTracking()) return;
        UUID actorId = currentUserId();
        String actorName = actorId == null ? "Système" : users.findById(actorId).map(User::getFullName).orElse(null);
        event.actor(actorId, currentRole(), actorName);
        if (scope.isActive()) {
            scope.addEvent(event);
        } else {
            dispatcher.dispatch(List.of(event));
        }
    }

    /**
     * Événement dont l'auteur est connu sans être encore authentifié (connexion, activation d'une invitation) :
     * l'acteur est fourni explicitement, l'événement est historisé immédiatement.
     */
    public void publishAs(BusinessEvent event, UUID actorId, String actorRole, String actorName) {
        if (event == null || actorId == null) return;
        event.actor(actorId, actorRole, actorName);
        dispatcher.dispatch(List.of(event));
    }

    public void publishAll(List<BusinessEvent> events) {
        events.forEach(this::publish);
    }
}
