package oliveconnectBE.controller;

import oliveconnectBE.dto.BusinessEventDtos.BusinessEventResponse;
import oliveconnectBE.dto.BusinessEventDtos.CollectionSummary;
import oliveconnectBE.service.impl.ActivityService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Historique des événements métier (activité récente, chronologie d'un objet) et indicateurs de collecte. */
@RestController
@RequestMapping("/api/business-events")
@PreAuthorize("hasAnyRole('COLLECTION_MANAGER','ADMIN')")
public class BusinessEventController {

    private final ActivityService activity;

    public BusinessEventController(ActivityService activity) {
        this.activity = activity;
    }

    @GetMapping("/recent")
    public List<BusinessEventResponse> recent(@RequestParam(defaultValue = "30") int limit) {
        return activity.recent(limit);
    }

    /** Chronologie complète d'une demande, d'une tournée, d'un verger, d'un incident… */
    @GetMapping("/entity/{id}")
    public List<BusinessEventResponse> timeline(@PathVariable UUID id, @RequestParam(defaultValue = "100") int limit) {
        return activity.timeline(id, limit);
    }

    @GetMapping("/summary")
    public CollectionSummary summary() {
        return activity.summary();
    }
}
