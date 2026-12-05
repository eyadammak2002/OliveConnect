package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.dto.IncidentDtos.AssigneeResponse;
import oliveconnectBE.dto.IncidentDtos.IncidentReportRequest;
import oliveconnectBE.dto.IncidentDtos.IncidentResponse;
import oliveconnectBE.dto.IncidentDtos.IncidentUpdateRequest;
import oliveconnectBE.service.impl.IncidentService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    private final IncidentService incidents;

    public IncidentController(IncidentService incidents) {
        this.incidents = incidents;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('COLLECTION_MANAGER','ADMIN','LOGISTICS_MANAGER','MILL_MANAGER')")
    public List<IncidentResponse> findAll() {
        return incidents.findAll();
    }

    @GetMapping("/tour/{tourId}")
    @PreAuthorize("hasAnyRole('COLLECTION_MANAGER','ADMIN','LOGISTICS_MANAGER','TEAM_LEADER','MILL_MANAGER')")
    public List<IncidentResponse> findByTour(@PathVariable UUID tourId) {
        return incidents.findByTour(tourId);
    }

    @GetMapping("/assignees")
    @PreAuthorize("hasRole('COLLECTION_MANAGER')")
    public List<AssigneeResponse> assignees() {
        return incidents.assignees();
    }

    /** Signalement d'un incident sur une livraison par le responsable du pressoir. */
    @PostMapping
    @PreAuthorize("hasRole('MILL_MANAGER')")
    public IncidentResponse report(@Valid @RequestBody IncidentReportRequest request, Authentication authentication) {
        return incidents.reportOnDelivery(request, UUID.fromString(authentication.getName()));
    }

    /** Prise en charge, changement de priorité ou de statut, résolution, clôture. */
    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('COLLECTION_MANAGER','MILL_MANAGER')")
    public IncidentResponse update(@PathVariable UUID id, @Valid @RequestBody IncidentUpdateRequest request,
                                   Authentication authentication) {
        String role = authentication.getAuthorities().stream().map(a -> a.getAuthority().replace("ROLE_", ""))
                .findFirst().orElse(null);
        return incidents.update(id, request, role);
    }
}
