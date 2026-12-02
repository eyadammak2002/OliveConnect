package oliveconnectBE.events;

import oliveconnectBE.entities.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;

/**
 * Historise les actions sur les comptes dans le journal d'activité (tables business_events_*) : création,
 * invitation, activation, changement de rôle, suppression, décisions sur les inscriptions et connexions.
 * Aucune donnée sensible n'est enregistrée : ni mot de passe, ni jeton, ni empreinte, ni adresse e-mail.
 * Ces événements n'ont pas de destinataire : ils alimentent le journal sans créer de notification.
 */
@Component
public class AccountEventTracker {

    private static final Logger log = LoggerFactory.getLogger(AccountEventTracker.class);
    static final Map<String, String> ROLE_LABELS = Map.of(
            "ADMIN", "Administrateur", "FARMER", "Agriculteur", "COLLECTION_MANAGER", "Responsable de collecte",
            "TEAM_LEADER", "Chef d'équipe", "LOGISTICS_MANAGER", "Responsable logistique", "MILL_MANAGER", "Responsable du pressoir");

    private final BusinessEventPublisher publisher;

    public AccountEventTracker(BusinessEventPublisher publisher) {
        this.publisher = publisher;
    }

    public void accountCreated(User user, boolean invited) {
        safely(() -> publisher.publish(userEvent(user, invited ? "ACCOUNT_INVITED" : "ACCOUNT_CREATED", null, user.getRole())
                .text(invited ? "Invitation envoyée" : "Compte créé",
                        (invited ? "Invitation envoyée à " : "Compte créé pour ") + name(user) + " (" + role(user.getRole()) + ").")));
    }

    public void accountUpdated(User before, User after) {
        safely(() -> {
            if (!Objects.equals(before.getRole(), after.getRole())) {
                publisher.publish(userEvent(after, "ACCOUNT_ROLE_CHANGED", before.getRole(), after.getRole())
                        .text("Rôle modifié", "Rôle de " + name(after) + " : " + role(before.getRole()) + " → "
                                + role(after.getRole()) + "."));
            } else if (!Objects.equals(before.getFullName(), after.getFullName())) {
                publisher.publish(userEvent(after, "ACCOUNT_UPDATED", after.getRole(), after.getRole())
                        .text("Compte modifié", "Nom du compte modifié : « " + nz(before.getFullName()) + " » → « "
                                + nz(after.getFullName()) + " »."));
            }
        });
    }

    public void accountDeleted(User user) {
        safely(() -> publisher.publish(userEvent(user, "ACCOUNT_DELETED", user.getRole(), null)
                .text("Compte supprimé", "Compte de " + name(user) + " (" + role(user.getRole()) + ") supprimé.")));
    }

    /** Invitation acceptée : l'utilisateur, non encore connecté, est l'auteur de l'action. */
    public void accountActivated(User user) {
        safely(() -> publisher.publishAs(userEvent(user, "ACCOUNT_ACTIVATED", "INACTIVE", "ACTIVE")
                        .text("Compte activé", name(user) + " a activé son compte (" + role(user.getRole()) + ")."),
                user.getId(), user.getRole(), user.getFullName()));
    }

    public void login(User user) {
        safely(() -> publisher.publishAs(userEvent(user, "AUTH_LOGIN", null, null)
                        .text("Connexion", name(user) + " s'est connecté(e) (" + role(user.getRole()) + ")."),
                user.getId(), user.getRole(), user.getFullName()));
    }

    public void registrationDecided(String fullName, boolean approved, java.util.UUID invitedUserId) {
        safely(() -> publisher.publish(BusinessEvent.of(BusinessEntityType.REGISTRATION_REQUEST, invitedUserId,
                        approved ? "REGISTRATION_APPROVED" : "REGISTRATION_REJECTED")
                .transition("PENDING", approved ? "APPROVED" : "REJECTED")
                .text(approved ? "Inscription acceptée" : "Inscription refusée",
                        "Demande d'inscription de « " + nz(fullName) + " » " + (approved ? "acceptée : invitation envoyée." : "refusée."))));
    }

    private static BusinessEvent userEvent(User user, String type, Object from, Object to) {
        return BusinessEvent.of(BusinessEntityType.USER, user.getId(), type)
                .transition(from, to)
                .meta("role", user.getRole());
    }

    private static String name(User user) {
        return "« " + nz(user.getFullName()) + " »";
    }

    private static String role(String role) {
        return role == null ? "—" : ROLE_LABELS.getOrDefault(role, role);
    }

    private static String nz(String value) {
        return value == null || value.isBlank() ? "—" : value.trim();
    }

    private void safely(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            // La traçabilité ne doit jamais faire échouer l'action sur le compte.
            log.error("Événement de compte non historisé.", ex);
        }
    }
}
