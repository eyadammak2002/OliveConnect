package oliveconnectBE.entities.enums;

/** Cycle de vie d'un incident terrain : ouvert → pris en charge → résolu → clôturé. */
public enum IncidentStatus {
    OPEN,
    IN_PROGRESS,
    RESOLVED,
    CLOSED
}
