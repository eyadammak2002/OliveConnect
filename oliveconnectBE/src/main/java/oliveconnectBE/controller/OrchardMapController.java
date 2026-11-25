package oliveconnectBE.controller;

import oliveconnectBE.dto.OrchardMapDTO;
import oliveconnectBE.dto.OrchardMapStatisticsDTO;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.service.interfaces.OrchardMapService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orchards/map")
public class OrchardMapController {

    private final OrchardMapService orchardMapService;

    public OrchardMapController(OrchardMapService orchardMapService) {
        this.orchardMapService = orchardMapService;
    }

    @GetMapping
    public List<OrchardMapDTO> findMap(Authentication authentication) {
        return orchardMapService.findMap(userId(authentication), role(authentication));
    }

    @GetMapping("/{id}")
    public OrchardMapDTO findById(Authentication authentication, @PathVariable UUID id) {
        return orchardMapService.findById(userId(authentication), role(authentication), id);
    }

    @GetMapping("/statistics")
    public OrchardMapStatisticsDTO statistics(Authentication authentication) {
        return orchardMapService.statistics(userId(authentication), role(authentication));
    }

    @GetMapping("/search")
    public List<OrchardMapDTO> search(
            Authentication authentication,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) UUID farmerId,
            @RequestParam(required = false) String variety,
            @RequestParam(required = false) MaturityStatus maturityStatus,
            @RequestParam(required = false) HarvestRequestStatus harvestStatus,
            @RequestParam(required = false) Boolean urgentAlert) {
        return orchardMapService.search(
                userId(authentication),
                role(authentication),
                query,
                farmerId,
                variety,
                maturityStatus,
                harvestStatus,
                urgentAlert);
    }

    private UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    private String role(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .findFirst()
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException(
                        "Rôle requis pour consulter la carte."));
    }
}
