package oliveconnectBE.controller;

import oliveconnectBE.dto.UserStatsDtos.UserStatsResponse;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.service.interfaces.UserStatsService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Statistiques du compte connecté, limitées au périmètre de son rôle. L'identité et le rôle sont lus dans le jeton
 * (aucun identifiant de compte n'est accepté en paramètre). Accès : tout rôle authentifié (SecurityConfig) ;
 * 401 sans authentification, 422 pour des paramètres invalides.
 */
@RestController
@RequestMapping("/api/stats")
public class UserStatsController {

    private final UserStatsService service;

    public UserStatsController(UserStatsService service) {
        this.service = service;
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
        return service.stats(userId(authentication), role(authentication), period, from, to, granularity, millId);
    }

    private static UUID userId(Authentication authentication) {
        try {
            return UUID.fromString(authentication.getName());
        } catch (RuntimeException ex) {
            throw new AccessDeniedException("Identité du compte invalide.");
        }
    }

    private static Role role(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> {
                    try {
                        return Role.valueOf(a.substring(5));
                    } catch (IllegalArgumentException ex) {
                        return null;
                    }
                })
                .filter(r -> r != null)
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("Rôle du compte inconnu."));
    }
}
