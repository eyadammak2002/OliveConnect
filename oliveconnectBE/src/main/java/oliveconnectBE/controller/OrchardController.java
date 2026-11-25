package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.dto.OrchardRequest;
import oliveconnectBE.dto.OrchardResponse;
import oliveconnectBE.service.interfaces.OrchardService;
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
@RequestMapping("/api/orchards")
public class OrchardController {

    private final OrchardService orchardService;

    public OrchardController(OrchardService orchardService) {
        this.orchardService = orchardService;
    }

    @GetMapping
    public List<OrchardResponse> findMine(Authentication authentication) {
        return orchardService.findMine(farmerId(authentication));
    }

    @GetMapping("/{id}")
    public OrchardResponse findOne(Authentication authentication, @PathVariable UUID id) {
        return orchardService.findMine(farmerId(authentication), id);
    }

    @PostMapping
    public ResponseEntity<OrchardResponse> create(
            Authentication authentication,
            @Valid @RequestBody OrchardRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orchardService.create(farmerId(authentication), request));
    }

    @PutMapping("/{id}")
    public OrchardResponse update(
            Authentication authentication,
            @PathVariable UUID id,
            @Valid @RequestBody OrchardRequest request) {
        return orchardService.update(farmerId(authentication), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable UUID id) {
        orchardService.delete(farmerId(authentication), id);
        return ResponseEntity.noContent().build();
    }

    private UUID farmerId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
