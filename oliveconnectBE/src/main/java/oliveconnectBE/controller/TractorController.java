
package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.config.ResourceRoles;
import oliveconnectBE.dto.TractorRequest;
import oliveconnectBE.dto.TractorResponse;
import oliveconnectBE.service.interfaces.TractorService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tractors")
@PreAuthorize(ResourceRoles.MANAGE)
public class TractorController {

    private final TractorService tractorService;

    public TractorController(TractorService tractorService) {
        this.tractorService = tractorService;
    }

    @PostMapping
    public ResponseEntity<TractorResponse> create(
            @Valid @RequestBody TractorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tractorService.create(request));
    }

    @GetMapping
    @PreAuthorize(ResourceRoles.READ)
    public List<TractorResponse> findAll(
            @RequestParam(required = false) Boolean available) {
        return tractorService.findAll(available);
    }

    @GetMapping("/{id}")
    @PreAuthorize(ResourceRoles.READ)
    public TractorResponse findById(@PathVariable UUID id) {
        return tractorService.findById(id);
    }

    @PutMapping("/{id}")
    public TractorResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody TractorRequest request) {
        return tractorService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        tractorService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
