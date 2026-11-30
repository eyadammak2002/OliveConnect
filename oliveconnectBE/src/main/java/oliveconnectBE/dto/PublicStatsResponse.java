package oliveconnectBE.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Chiffres clés publics de la coopérative, calculés à partir des données réelles.
 * harvestedKgSeason vaut null si aucune réception n'a été enregistrée depuis le début de la campagne.
 */
public record PublicStatsResponse(
        long orchardCount,
        long millCount,
        List<String> varieties,
        Double harvestedKgSeason,
        LocalDate seasonStart) {
}
