package oliveconnectBE.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

import oliveconnectBE.dto.BenneRequest;
import oliveconnectBE.dto.BenneResponse;
import oliveconnectBE.service.interfaces.BenneService;
import oliveconnectBE.config.ResourceRoles;

@RestController
@RequestMapping("/api/bennes")
@PreAuthorize(ResourceRoles.MANAGE)
public class BenneController {

    private final BenneService benneService;

    public BenneController(BenneService benneService) {
        this.benneService = benneService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BenneResponse create(
        @Valid @RequestBody BenneRequest request
    ) {
        return benneService.create(request);
    }

    @GetMapping
    @PreAuthorize(ResourceRoles.READ)
    public List<BenneResponse> findAll(
        @RequestParam(required = false) Boolean available
    ) {
        return benneService.findAll(available);
    }

    @GetMapping("/{id}")
    @PreAuthorize(ResourceRoles.READ)
    public BenneResponse findById(@PathVariable UUID id) {
        return benneService.findById(id);
    }

    @PutMapping("/{id}")
    public BenneResponse update(
        @PathVariable UUID id,
        @Valid @RequestBody BenneRequest request
    ) {
        return benneService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        benneService.delete(id);
    }
}