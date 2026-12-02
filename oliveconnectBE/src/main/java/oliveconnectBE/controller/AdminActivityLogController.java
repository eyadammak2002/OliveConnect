package oliveconnectBE.controller;

import oliveconnectBE.dto.ActivityLogDtos.ActivityLogResponse;
import oliveconnectBE.service.impl.ActivityLogService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Journal d'activité (administrateur), en lecture seule : aucun endpoint ne permet de créer, modifier ou supprimer
 * un événement. Accès : rôle ADMIN (SecurityConfig et ci-dessous) ; 401 sans authentification, 403 pour un autre
 * rôle, 422 pour des paramètres invalides.
 */
@RestController
@RequestMapping("/api/admin/activity-log")
@PreAuthorize("hasRole('ADMIN')")
public class AdminActivityLogController {

    private final ActivityLogService service;

    public AdminActivityLogController(ActivityLogService service) {
        this.service = service;
    }

    /**
     * {@code period} : 7d (défaut), 30d, 90d, 1y ou custom (avec from et to, YYYY-MM-DD). Filtres de la liste :
     * {@code category}, {@code actorId}, {@code role}, {@code important}, {@code q} (recherche) ; pagination
     * {@code page} (à partir de 0) et {@code size}.
     */
    @GetMapping
    public ActivityLogResponse log(@RequestParam(defaultValue = "7d") String period,
                                   @RequestParam(required = false) String from,
                                   @RequestParam(required = false) String to,
                                   @RequestParam(required = false) String category,
                                   @RequestParam(required = false) UUID actorId,
                                   @RequestParam(required = false) String role,
                                   @RequestParam(required = false) Boolean important,
                                   @RequestParam(required = false) String q,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return service.log(period, from, to, category, actorId, role, important, q, page, size);
    }
}
