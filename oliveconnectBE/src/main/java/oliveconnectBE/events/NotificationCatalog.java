package oliveconnectBE.events;

import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.NotificationPriority;
import oliveconnectBE.entities.enums.Role;

import java.util.HashMap;
import java.util.Map;

import static oliveconnectBE.entities.enums.NotificationDirection.BACKWARD;
import static oliveconnectBE.entities.enums.NotificationDirection.FORWARD;
import static oliveconnectBE.entities.enums.NotificationPriority.HIGH;
import static oliveconnectBE.entities.enums.NotificationPriority.LOW;
import static oliveconnectBE.entities.enums.NotificationPriority.NORMAL;

/**
 * Catalogue des types de notification : pour chaque type (le même code que l'historique des événements métier),
 * le sens FORWARD / BACKWARD, la priorité par défaut, l'action métier qui l'a déclenché, le statut atteint
 * et l'action attendue du destinataire (éventuellement propre à son rôle).
 * <p>Les types restent des chaînes (stockées telles quelles en base et partagées avec {@code business_events}) :
 * ce catalogue en est le registre unique. Un type inconnu est traité comme FORWARD / NORMAL.
 */
public final class NotificationCatalog {

    /** Définition d'un type de notification. {@code newStatus} est le statut atteint quand il est toujours le même. */
    public record Definition(NotificationDirection direction, NotificationPriority priority, String action,
                             String newStatus, String expectedAction, Map<Role, String> expectedActionByRole) {

        /** Action attendue du destinataire, propre à son rôle si elle est définie. */
        public String expectedActionFor(String role) {
            if (role != null && expectedActionByRole != null) {
                for (Map.Entry<Role, String> entry : expectedActionByRole.entrySet()) {
                    if (entry.getKey().name().equals(role)) return entry.getValue();
                }
            }
            return expectedAction;
        }
    }

    private static final Definition UNKNOWN = new Definition(FORWARD, NORMAL, null, null, null, Map.of());
    private static final Map<String, Definition> TYPES = new HashMap<>();

    static {
        // ---------------------------------------------------------------- comptes
        forward("REGISTRATION_REQUEST", NORMAL, "Demande d'inscription", "PENDING",
                "Examiner la demande puis l'approuver ou la refuser.");

        // ---------------------------------------------------------------- demandes de récolte
        forward("HARVEST_REQUEST_CREATED", NORMAL, "Création d'une demande de récolte", "PENDING",
                "Examiner la demande puis la valider ou la refuser.");
        forward("HARVEST_REQUEST_UPDATED", LOW, "Modification d'une demande de récolte", null,
                "Vérifier les nouvelles informations de la demande.");
        forward("HARVEST_REQUEST_APPROVED", NORMAL, "Validation de la demande", "APPROVED",
                "Aucune action : la coopérative planifiera la collecte.");
        backward("HARVEST_REQUEST_REJECTED", HIGH, "Refus de la demande", "CANCELLED",
                "Consulter le motif, corriger puis soumettre une nouvelle demande si nécessaire.");
        backward("HARVEST_REQUEST_CANCELLED", HIGH, "Annulation de la demande par l'agriculteur", "CANCELLED",
                "Retirer la demande de la planification et ajuster la tournée concernée.",
                Map.of(Role.TEAM_LEADER, "Ne pas collecter ce verger : il est retiré de la tournée.",
                        Role.LOGISTICS_MANAGER, "Ajuster les ressources de la tournée concernée."));
        forward("HARVEST_REQUEST_SCHEDULED", NORMAL, "Planification dans une tournée", "SCHEDULED",
                "Préparer le verger pour la date de collecte prévue.");
        backward("HARVEST_REQUEST_UNSCHEDULED", HIGH, "Retrait d'une tournée", "APPROVED",
                "Replanifier la demande dans une nouvelle tournée.");
        forward("HARVEST_REQUEST_IN_PROGRESS", NORMAL, "Démarrage de la récolte", "SCHEDULED", null);
        forward("HARVEST_REQUEST_COMPLETED", NORMAL, "Fin de la récolte", "COMPLETED", null);
        forward("HARVEST_REQUEST_TOUR_CHANGED", LOW, "Changement de planification", null, null);
        forward("HARVEST_REQUEST_STATUS_CHANGED", NORMAL, "Changement de statut de la demande", null, null);

        // ---------------------------------------------------------------- tournées
        forward("TOUR_PLANNED", NORMAL, "Planification d'une tournée", "PLANNED", null,
                Map.of(Role.MILL_MANAGER, "Prévoir la capacité de réception pour cette livraison.",
                        Role.FARMER, "Préparer le verger pour la date de collecte."));
        forward("TOUR_PLANNED_LOGISTICS", NORMAL, "Planification d'une tournée", "PLANNED",
                "Préparer et vérifier les tracteurs, bennes et ouvriers affectés.");
        forward("TOUR_ASSIGNED", HIGH, "Affectation d'une tournée", "PLANNED",
                "Consulter la tournée et préparer l'équipe et le matériel.");
        forward("TOUR_UPDATED", NORMAL, "Modification d'une tournée", null,
                "Vérifier les changements de la tournée.");
        forward("TOUR_RESCHEDULED", HIGH, "Report d'une tournée", null,
                "Prendre en compte la nouvelle date de collecte.");
        forward("TOUR_RESOURCES_CHANGED", NORMAL, "Modification des ressources affectées", null,
                "Vérifier les ressources affectées à la tournée.");
        backward("TOUR_CANCELLED", HIGH, "Annulation d'une tournée", "CANCELLED",
                "Replanifier les demandes de la tournée annulée.",
                Map.of(Role.FARMER, "Aucune action : votre demande reste validée et sera replanifiée.",
                        Role.TEAM_LEADER, "Ne pas partir en collecte : la tournée est annulée.",
                        Role.LOGISTICS_MANAGER, "Libérer et réaffecter les ressources réservées.",
                        Role.MILL_MANAGER, "Libérer la capacité réservée pour cette livraison."));
        forward("TOUR_STARTED", NORMAL, "Démarrage d'une tournée", "IN_PROGRESS", null,
                Map.of(Role.COLLECTION_MANAGER, "Suivre l'avancement de la collecte.",
                        Role.MILL_MANAGER, "Préparer l'arrivée de la livraison."));
        forward("TOUR_STATUS_CHANGED", NORMAL, "Changement de statut d'une tournée", null, null);
        backward("TOUR_DELAYED", HIGH, "Retard de démarrage", "PLANNED",
                "Contacter le chef d'équipe et replanifier la tournée si nécessaire.",
                Map.of(Role.TEAM_LEADER, "Démarrer la tournée ou signaler le problème à la coopérative."));
        forward("TOUR_STOP_HARVESTED", NORMAL, "Récolte d'un verger terminée", "COMPLETED", null);
        forward("TOUR_HARVESTED", NORMAL, "Fin de la récolte de la tournée", null,
                "Préparer la réception de la livraison au pressoir.");
        forward("TOUR_COMPLETED", NORMAL, "Clôture d'une tournée", "COMPLETED", null,
                Map.of(Role.COLLECTION_MANAGER, "Contrôler le bilan de la tournée.",
                        Role.MILL_MANAGER, "Enregistrer la réception de la livraison."));
        forward("TOUR_RECEIVED", NORMAL, "Réception au pressoir", "RECEIVED", null);
        forward("HARVEST_QUANTITY_UPDATED", LOW, "Mise à jour de la quantité récoltée", null, null);
        forward("ORCHARD_HARVEST_COMPLETED", NORMAL, "Récolte d'un verger terminée", "COMPLETED", null);
        backward("ORCHARD_HARVEST_REOPENED", NORMAL, "Réouverture de la récolte d'un verger", null,
                "Vérifier la quantité récoltée de ce verger.");

        // ---------------------------------------------------------------- vergers
        forward("ORCHARD_CREATED", LOW, "Création d'un verger", null, null);
        forward("ORCHARD_UPDATED", LOW, "Modification d'un verger", null, null);
        backward("ORCHARD_DELETED", NORMAL, "Suppression d'un verger", null,
                "Retirer ce verger de la planification s'il y figurait.");
        forward("ORCHARD_MATURITY_CHANGED", NORMAL, "Changement de maturité", null,
                "Planifier la collecte si la maturité est optimale ou urgente.",
                Map.of(Role.FARMER, "Vérifier la maturité indiquée pour votre verger."));
        forward("ORCHARD_STATUS_CHANGED", NORMAL, "Changement d'état du verger", null, null);
        forward("ORCHARD_ALERT", HIGH, "Signalement d'un problème sur un verger", "DETECTED",
                "Évaluer le risque et organiser une visite du verger.");
        forward("DIAGNOSIS_ALERT", HIGH, "Signalement d'un problème sur un verger", "DETECTED",
                "Évaluer le risque et organiser une visite du verger.");

        // ---------------------------------------------------------------- incidents
        forward("INCIDENT_REPORTED", HIGH, "Signalement d'un incident", "OPEN", "Prendre en charge l'incident.",
                Map.of(Role.LOGISTICS_MANAGER, "Vérifier si une intervention logistique est nécessaire."));
        forward("FIELD_INCIDENT_SENT", HIGH, "Signalement d'un incident", "OPEN", null);
        forward("FIELD_INCIDENT_FARMER", NORMAL, "Incident sur votre verger", "OPEN", null);
        forward("INCIDENT_ASSIGNED", NORMAL, "Prise en charge de l'incident", null, null);
        forward("INCIDENT_RESOLVED", NORMAL, "Résolution de l'incident", "RESOLVED",
                "Vérifier la résolution puis clôturer l'incident.",
                Map.of(Role.FARMER, "Aucune action : l'incident est résolu.",
                        Role.TEAM_LEADER, "Aucune action : l'incident est résolu."));
        forward("INCIDENT_CLOSED", LOW, "Clôture de l'incident", "CLOSED", null);
        backward("INCIDENT_REOPENED", HIGH, "Réouverture de l'incident", null,
                "Reprendre le traitement de l'incident.");
        forward("INCIDENT_STATUS_CHANGED", NORMAL, "Changement de statut de l'incident", null, null);
        forward("INCIDENT_PRIORITY_CHANGED", NORMAL, "Changement de priorité de l'incident", null, null);
        forward("INCIDENT_UPDATED", LOW, "Mise à jour de l'incident", null, null);

        // ---------------------------------------------------------------- réceptions et pressoirs
        forward("RECEIPT_RECORDED", NORMAL, "Enregistrement de la réception (poids et qualité)", "RECEIVED", null,
                Map.of(Role.MILL_MANAGER, "Contrôler la pesée puis valider ou refuser la réception.",
                        Role.COLLECTION_MANAGER, "Vérifier le poids et la qualité réceptionnés."));
        backward("RECEIPT_UPDATED", NORMAL, "Correction de la réception", null,
                "Vérifier les valeurs corrigées de la réception.");
        forward("RECEIPT_VALIDATED", NORMAL, "Validation de la réception", "VALIDATED", null);
        backward("RECEIPT_REFUSED", HIGH, "Refus de la réception", "REFUSED",
                "Consulter le motif et organiser la reprise ou la correction de la livraison.",
                Map.of(Role.FARMER, "Consulter le motif du refus ; la coopérative vous recontactera."));
        forward("RECEIPT_CLOSED", LOW, "Clôture de la réception", "CLOSED", null);
        forward("RECEIPT_STATUS_CHANGED", NORMAL, "Changement de statut de la réception", null, null);
        forward("MILL_UPDATED", LOW, "Modification d'un pressoir", null, null);
        forward("MILL_CAPACITY_UPDATED", LOW, "Mise à jour de la capacité du pressoir", null, null);
        forward("MILL_STATUS_CHANGED", NORMAL, "Changement d'état du pressoir", null, null);

        // ---------------------------------------------------------------- ressources
        forward("RESOURCE_CREATED", LOW, "Création d'une ressource", null, null);
        forward("RESOURCE_UPDATED", LOW, "Modification d'une ressource", null, null);
        forward("RESOURCE_DELETED", LOW, "Suppression d'une ressource", null, null);
        forward("RESOURCE_AVAILABLE", LOW, "Remise en service d'une ressource", null, null);
        backward("RESOURCE_UNAVAILABLE", HIGH, "Indisponibilité d'une ressource", null,
                "Remplacer la ressource ou replanifier la tournée impactée.");
        forward("RESOURCE_STATUS_CHANGED", NORMAL, "Changement d'état d'une ressource", null, null);
    }

    private NotificationCatalog() { }

    public static Definition of(String type) {
        return type == null ? UNKNOWN : TYPES.getOrDefault(type, UNKNOWN);
    }

    private static void forward(String type, NotificationPriority priority, String action, String newStatus,
                                String expectedAction) {
        forward(type, priority, action, newStatus, expectedAction, Map.of());
    }

    private static void forward(String type, NotificationPriority priority, String action, String newStatus,
                                String expectedAction, Map<Role, String> byRole) {
        TYPES.put(type, new Definition(FORWARD, priority, action, newStatus, expectedAction, byRole));
    }

    private static void backward(String type, NotificationPriority priority, String action, String newStatus,
                                 String expectedAction) {
        backward(type, priority, action, newStatus, expectedAction, Map.of());
    }

    private static void backward(String type, NotificationPriority priority, String action, String newStatus,
                                 String expectedAction, Map<Role, String> byRole) {
        TYPES.put(type, new Definition(BACKWARD, priority, action, newStatus, expectedAction, byRole));
    }
}
