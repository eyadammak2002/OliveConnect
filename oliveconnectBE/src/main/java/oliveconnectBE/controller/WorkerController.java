package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.config.ResourceRoles;
import oliveconnectBE.dto.WorkerRequest;
import oliveconnectBE.dto.WorkerResponse;
import oliveconnectBE.service.interfaces.WorkerService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/workers")
@PreAuthorize(ResourceRoles.MANAGE)   // par défaut : écriture réservée au responsable logistique et à l'admin
public class WorkerController {

    private final WorkerService workerService;

    public WorkerController(WorkerService workerService) {
        this.workerService = workerService;
    }

    @PostMapping
    public ResponseEntity<WorkerResponse> create(@Valid @RequestBody WorkerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workerService.create(request));
    }

    @GetMapping
    @PreAuthorize(ResourceRoles.READ)   // lecture aussi ouverte au responsable de collecte
    public List<WorkerResponse> findAll(@RequestParam(required = false) Boolean available) {
        return workerService.findAll(available);
    }

    @GetMapping("/{id}")
    @PreAuthorize(ResourceRoles.READ)
    public WorkerResponse findById(@PathVariable UUID id) { return workerService.findById(id); }

    @PutMapping("/{id}")
    public WorkerResponse update(@PathVariable UUID id, @Valid @RequestBody WorkerRequest request) {
        return workerService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        workerService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
