package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.dto.FieldIncidentRequest;
import oliveconnectBE.dto.StopHarvestRequest;
import oliveconnectBE.dto.TeamLeaderResponse;
import oliveconnectBE.dto.TourCalendarResponse;
import oliveconnectBE.dto.TourCompletionRequest;
import oliveconnectBE.dto.TourCreateRequest;
import oliveconnectBE.dto.TourResponse;
import oliveconnectBE.dto.TourUpdateRequest;
import oliveconnectBE.dto.TourPlanningDtos.CalendarDaySummaryDTO;
import oliveconnectBE.dto.TourPlanningDtos.OptimizeRouteRequest;
import oliveconnectBE.dto.TourPlanningDtos.OptimizedRouteDTO;
import oliveconnectBE.dto.TourPlanningDtos.PlanningContextDTO;
import oliveconnectBE.service.impl.TourPlanningServiceImpl;
import oliveconnectBE.service.impl.TourCalendarServiceImpl;
import oliveconnectBE.service.interfaces.TourService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tours")
public class TourController {

    private final TourService service;
    private final TourCalendarServiceImpl calendarService;
    private final TourPlanningServiceImpl planningService;
    private final oliveconnectBE.service.interfaces.ReceiptService receiptService;

    public TourController(TourService service, TourCalendarServiceImpl calendarService,
                          TourPlanningServiceImpl planningService,
                          oliveconnectBE.service.interfaces.ReceiptService receiptService) {
        this.receiptService = receiptService;
        this.service = service;
        this.calendarService = calendarService;
        this.planningService = planningService;
    }

    /** Résumé de chaque jour du mois : tournées, risque de pluie, ressources libres, jour bloqué. */
    @GetMapping("/calendar-summary")
    public List<CalendarDaySummaryDTO> calendarSummary(@RequestParam String month,
                                                       @RequestParam(required = false) UUID excludeTourId) {
        YearMonth parsed;
        try {
            parsed = YearMonth.parse(month);
        } catch (java.time.format.DateTimeParseException exception) {
            throw new IllegalArgumentException("Mois invalide : utilisez le format YYYY-MM.");
        }
        return planningService.calendarSummary(parsed, excludeTourId);
    }

    /** Demandes validées, ressources libres, pressoirs et météo d'une date, en un seul appel. */
    @GetMapping("/planning-context")
    public PlanningContextDTO planningContext(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                              @RequestParam(required = false) UUID excludeTourId) {
        return planningService.planningContext(date, excludeTourId);
    }

    /** Ordonne les étapes (Haversine) pour le chemin le plus court se terminant au pressoir. */
    @PostMapping("/optimize-route")
    public OptimizedRouteDTO optimizeRoute(@Valid @RequestBody OptimizeRouteRequest request) {
        return planningService.optimizeRoute(request);
    }

    /** Ancien calendrier (une tournée par jour) — remplacé par /calendar-summary, conservé pour compatibilité. */
    @GetMapping("/calendar")
    public TourCalendarResponse calendar(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                         @RequestParam(required = false) List<UUID> requestIds,
                                         @RequestParam(required = false) UUID excludeTourId) {
        return calendarService.calendar(from, to, requestIds, excludeTourId);
    }

    @PostMapping
    public ResponseEntity<TourResponse> create(Authentication authentication,
                                                @Valid @RequestBody TourCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(userId(authentication), request));
    }

    @PutMapping("/{id}")
    public TourResponse update(@PathVariable UUID id, @Valid @RequestBody TourUpdateRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<Void> cancel(@PathVariable UUID id) {
        service.cancel(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public List<TourResponse> findAll() { return service.findAll(); }

    @GetMapping("/my")
    public List<TourResponse> findMine(Authentication authentication) {
        return service.findMine(userId(authentication));
    }

    @GetMapping("/team-leaders")
    public List<TeamLeaderResponse> findTeamLeaders() { return service.findTeamLeaders(); }

    @PatchMapping("/{id}/start")
    public TourResponse start(Authentication authentication, @PathVariable UUID id) {
        return service.start(userId(authentication), id);
    }

    @PatchMapping("/{id}/complete")
    public TourResponse complete(Authentication authentication, @PathVariable UUID id,
                                 @Valid @RequestBody TourCompletionRequest request) {
        return service.complete(userId(authentication), id, request);
    }

    /** Responsable du pressoir : réception d'une tournée (pesée, qualité, capacité restante). */
    @PatchMapping("/{id}/pressoir-reception")
    public oliveconnectBE.dto.ReceiptResponse receiveAtPressoir(Authentication authentication, @PathVariable UUID id,
            @Valid @RequestBody oliveconnectBE.dto.PressoirDtos.PressoirReceptionRequest request) {
        return receiptService.receiveTour(id, request, userId(authentication));
    }

    @PatchMapping("/{id}/stops/{requestId}/harvest")
    public TourResponse recordStopHarvest(Authentication authentication, @PathVariable UUID id,
                                          @PathVariable UUID requestId,
                                          @Valid @RequestBody StopHarvestRequest request) {
        return service.recordStopHarvest(userId(authentication), id, requestId, request);
    }

    @PostMapping("/{id}/incidents")
    public ResponseEntity<Void> reportIncident(Authentication authentication, @PathVariable UUID id,
                                               @Valid @RequestBody FieldIncidentRequest request) {
        service.reportIncident(userId(authentication), id, request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    private UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}