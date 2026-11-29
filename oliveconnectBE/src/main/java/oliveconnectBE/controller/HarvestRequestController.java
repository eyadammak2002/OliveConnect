package oliveconnectBE.controller;

import java.time.YearMonth;

import java.time.LocalDate;

import oliveconnectBE.dto.HarvestSlotDtos;

import jakarta.validation.Valid;
import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.HarvestRequestSubmission;
import oliveconnectBE.dto.HarvestRequestDecision;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/harvest-requests")
public class HarvestRequestController {

    private final HarvestRequestService service;

    public HarvestRequestController(HarvestRequestService service) {
        this.service = service;
    }

    @GetMapping("/my")
    public List<HarvestRequestResponse> findMine(Authentication authentication) {
        return service.findMine(farmerId(authentication));
    }

    @GetMapping
    public List<HarvestRequestResponse> findQueue(
            @RequestParam(required = false) HarvestRequestStatus status,
            @RequestParam(required = false) HarvestRequestType type) {
        return service.findQueue(status, type);
    }

    /** Calendrier : nombre de créneaux libres (08:00-17:00) pour chaque jour du mois (format YYYY-MM). */
    @GetMapping("/availability")
    public List<HarvestSlotDtos.DayAvailability> availability(@RequestParam String month) {
        return service.availability(YearMonth.parse(month));
    }

    /** Emploi du temps d'une journée (format YYYY-MM-DD), créneau par créneau. */
    @GetMapping("/day-schedule")
    public List<HarvestSlotDtos.DaySlot> daySchedule(Authentication authentication, @RequestParam String date) {
        boolean manager = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_COLLECTION_MANAGER") || a.getAuthority().equals("ROLE_ADMIN"));
        return service.daySchedule(LocalDate.parse(date), farmerId(authentication), manager);
    }

    @GetMapping("/approved")
    public List<HarvestRequestResponse> findApproved() {
        return service.findApproved();
    }

    @PostMapping
    public ResponseEntity<HarvestRequestResponse> create(
            Authentication authentication,
            @Valid @RequestBody HarvestRequestSubmission request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(farmerId(authentication), request));
    }

    @PutMapping("/{id}")
    public HarvestRequestResponse update(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody HarvestRequestSubmission request) {
        return service.update(farmerId(authentication), id, request);
    }

    @PatchMapping("/{id}/cancel")
    public HarvestRequestResponse cancel(Authentication authentication, @PathVariable UUID id) {
        return service.cancel(farmerId(authentication), id);
    }

    @DeleteMapping("/{id}")
    public HarvestRequestResponse legacyCancel(Authentication authentication, @PathVariable UUID id) {
        return service.cancel(farmerId(authentication), id);
    }

    @PatchMapping("/{id}/approve")
    public HarvestRequestResponse approve(@PathVariable UUID id) {
        return service.approve(id);
    }

    @PatchMapping("/{id}/reject")
    public HarvestRequestResponse reject(@PathVariable UUID id, @Valid @RequestBody HarvestRequestDecision decision) {
        return service.reject(id, decision.reason());
    }

    private UUID farmerId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
