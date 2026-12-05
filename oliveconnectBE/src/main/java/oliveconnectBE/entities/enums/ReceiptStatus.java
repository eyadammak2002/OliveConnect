package oliveconnectBE.entities.enums;

/**
 * Cycle de vie d'une réception au pressoir : pesée enregistrée (modifiable), puis validée ou refusée,
 * puis clôturée (définitive). Une réception historique sans statut est considérée comme RECEIVED.
 */
public enum ReceiptStatus {
    RECEIVED,
    VALIDATED,
    REFUSED,
    CLOSED
}
