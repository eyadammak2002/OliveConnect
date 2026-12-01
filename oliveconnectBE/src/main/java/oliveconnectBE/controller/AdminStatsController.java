package oliveconnectBE.controller;

import oliveconnectBE.dto.AdminStatsDtos.AdminStatsResponse;
import oliveconnectBE.service.interfaces.AdminStatsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Statistiques et analyses (administrateur). Accès : rôle ADMIN (SecurityConfig) ; 401 sans authentification,
 * 403 pour un autre rôle, 422 pour des paramètres invalides.
 */
@RestController
@RequestMapping("/api/admin/stats")
public class AdminStatsController {

    private final AdminStatsService service;

    public AdminStatsController(AdminStatsService service) {
        this.service = service;
    }

    /**
     * {@code period} : week, month, season (défaut), year, 30d ou custom (avec from et to au format YYYY-MM-DD) ;
     * {@code granularity} : day, week ou month ; {@code millId} : filtre sur un pressoir.
     */
    @GetMapping
    public AdminStatsResponse stats(@RequestParam(defaultValue = "season") String period,
                                    @RequestParam(required = false) String from,
                                    @RequestParam(required = false) String to,
                                    @RequestParam(required = false) String granularity,
                                    @RequestParam(required = false) UUID millId) {
        return service.stats(period, from, to, granularity, millId);
    }
}
