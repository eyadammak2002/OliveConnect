package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.dto.TeamLeaderResponse;
import oliveconnectBE.dto.TourCompletionRequest;
import oliveconnectBE.dto.TourCreateRequest;
import oliveconnectBE.dto.TourResponse;
import oliveconnectBE.dto.TourUpdateRequest;
import oliveconnectBE.service.interfaces.TourService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tours")
public class TourController {

    private final TourService service;

    public TourController(TourService service) {
        this.service = service;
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

    private UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}