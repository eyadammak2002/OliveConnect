package oliveconnectBE.controller;

import oliveconnectBE.dto.UserStatsDtos.UserStatsResponse;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.service.interfaces.AuthService;
import oliveconnectBE.service.interfaces.UserStatsService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Statistiques du compte connecté, limitées au périmètre du rôle courant. L'identité vient du jeton et le rôle
 * du profil actuel (aucun identifiant de compte n'est accepté en paramètre). Accès : tout rôle authentifié ;
 * 401 sans authentification, 422 pour des paramètres invalides.
 */
@RestController
@RequestMapping("/api/stats")
public class UserStatsController {

    private final UserStatsService service;
    private final AuthService authService;

    public UserStatsController(UserStatsService service, AuthService authService) {
        this.service = service;
        this.authService = authService;
    }

    /**
     * Mêmes paramètres que {@code GET /api/admin/stats}. {@code millId} n'est accepté que pour les rôles qui
     * consultent les pressoirs (administrateur, responsable de collecte, responsable du pressoir).
     */
    @GetMapping("/me")
    public UserStatsResponse myStats(Authentication authentication,
                                     @RequestParam(defaultValue = "season") String period,
                                     @RequestParam(required = false) String from,
                                     @RequestParam(required = false) String to,
                                     @RequestParam(required = false) String granularity,
                                     @RequestParam(required = false) UUID millId) {
        UUID userId = userId(authentication);
        Role role = Role.valueOf(authService.currentUser(userId).role());
        return service.stats(userId, role, period, from, to, granularity, millId);
    }

    private static UUID userId(Authentication authentication) {
        try {
            return UUID.fromString(authentication.getName());
        } catch (RuntimeException ex) {
            throw new AccessDeniedException("Identité du compte invalide.");
        }
    }
}
