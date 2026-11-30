package oliveconnectBE.controller;

import oliveconnectBE.dto.PublicOrchardResponse;
import oliveconnectBE.dto.PublicStatsResponse;
import oliveconnectBE.service.impl.PublicStatsService;
import oliveconnectBE.service.interfaces.OrchardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/public")
public class PublicController {

    private final OrchardService orchardService;
    private final PublicStatsService statsService;

    public PublicController(OrchardService orchardService, PublicStatsService statsService) {
        this.orchardService = orchardService;
        this.statsService = statsService;
    }

    @GetMapping("/orchards")
    public List<PublicOrchardResponse> findPublicOrchards() {
        return orchardService.findPublic();
    }

    /** Chiffres clés de la page d'accueil (accès libre, aucune donnée personnelle). */
    @GetMapping("/stats")
    public PublicStatsResponse stats() {
        return statsService.stats();
    }
}
