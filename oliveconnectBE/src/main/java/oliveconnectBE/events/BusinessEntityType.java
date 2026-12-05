package oliveconnectBE.events;

/** Objets métier dont le cycle de vie est historisé. */
public enum BusinessEntityType {
    HARVEST_REQUEST,
    TOUR,
    ORCHARD,
    INCIDENT,
    RECEIPT,
    RESOURCE,
    MILL,
    /** Compte utilisateur (création, invitation, activation, rôle, suppression, connexion). */
    USER,
    /** Demande d'inscription d'un agriculteur (décision de l'administrateur). */
    REGISTRATION_REQUEST
}
