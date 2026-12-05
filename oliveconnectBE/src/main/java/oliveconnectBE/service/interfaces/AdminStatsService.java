package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.AdminStatsDtos.AdminStatsResponse;

import java.util.UUID;

public interface AdminStatsService {

    /**
     * Statistiques de la période demandée.
     *
     * @param period      {@code week}, {@code month}, {@code season}, {@code year}, {@code 30d} ou {@code custom}
     * @param from        début (YYYY-MM-DD), requis pour {@code custom} uniquement
     * @param to          fin incluse (YYYY-MM-DD), requise pour {@code custom} uniquement
     * @param granularity {@code day}, {@code week} ou {@code month} ; choisie selon la durée si absente
     * @param millId      pressoir (tournées et réceptions de ce pressoir uniquement), ou null pour tous
     * @throws oliveconnectBE.exception.InvalidStatsQueryException paramètres invalides (422)
     */
    AdminStatsResponse stats(String period, String from, String to, String granularity, UUID millId);
}
