package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;

import java.math.BigDecimal;

/**
 * Vue publique d'un verger (rôle Visiteur). Aucune donnée personnelle de l'agriculteur.
 * Les coordonnées sont arrondies à 2 décimales (~1 km) : elles situent la zone du verger
 * sur la carte publique sans révéler l'emplacement exact de la parcelle.
 */
public record PublicOrchardResponse(
        String name,
        String governorate,
        String delegation,
        BigDecimal area,
        String oliveVarieties,
        Integer oliveTreeCount,
        MaturityStatus maturityStatus,
        OrchardStatus orchardStatus,
        Double approxLatitude,
        Double approxLongitude) {
}
