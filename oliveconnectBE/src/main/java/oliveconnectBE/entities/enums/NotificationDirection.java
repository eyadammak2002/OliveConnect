package oliveconnectBE.entities.enums;

/**
 * Sens d'une notification dans le workflow.
 * <ul>
 *   <li>FORWARD : l'action fait avancer le processus vers l'acteur suivant (qui doit intervenir ou être informé) ;</li>
 *   <li>BACKWARD : l'action renvoie le traitement vers un acteur précédent (refus, annulation, correction,
 *       ressource manquante…). Une notification BACKWARD ne change jamais de statut par elle-même.</li>
 * </ul>
 */
public enum NotificationDirection {
    FORWARD,
    BACKWARD
}
