package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.UserStatsDtos.UserStatsResponse;
import oliveconnectBE.entities.enums.Role;

import java.util.UUID;

public interface UserStatsService {

    /**
     * Statistiques du compte connecté, limitées au périmètre de son rôle. L'identité et le rôle proviennent
     * exclusivement du jeton d'authentification (jamais d'un paramètre de requête).
     *
     * @param userId      identifiant du compte authentifié
     * @param role        rôle du compte authentifié
     * @param period      {@code week}, {@code month}, {@code season}, {@code year}, {@code 30d} ou {@code custom}
     * @param from        début (YYYY-MM-DD), requis pour {@code custom} uniquement
     * @param to          fin incluse (YYYY-MM-DD), requise pour {@code custom} uniquement
     * @param granularity {@code day}, {@code week} ou {@code month} ; choisie selon la durée si absente
     * @param millId      filtre pressoir, accepté uniquement pour les rôles qui consultent les pressoirs
     * @throws oliveconnectBE.exception.InvalidStatsQueryException paramètres invalides (422)
     */
    UserStatsResponse stats(UUID userId, Role role, String period, String from, String to, String granularity,
                            UUID millId);
}
