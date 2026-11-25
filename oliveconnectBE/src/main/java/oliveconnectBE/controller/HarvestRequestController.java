package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.dto.HarvestRequestResponse;
import oliveconnectBE.dto.HarvestRequestSubmission;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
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

    @GetMapping
    public List<HarvestRequestResponse> findMine(Authentication authentication) {
        return service.findMine(farmerId(authentication));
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

    @DeleteMapping("/{id}")
    public HarvestRequestResponse cancel(Authentication authentication, @PathVariable UUID id) {
        return service.cancel(farmerId(authentication), id);
    }

    private UUID farmerId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
