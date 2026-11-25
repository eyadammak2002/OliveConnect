package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.dto.OliveVarietyRequest;
import oliveconnectBE.dto.OliveVarietyResponse;
import oliveconnectBE.service.interfaces.OliveVarietyService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/olive-varieties")
public class OliveVarietyController {

    private final OliveVarietyService service;

    public OliveVarietyController(OliveVarietyService service) {
        this.service = service;
    }

    @GetMapping("/active")
    public List<OliveVarietyResponse> findActive() {
        return service.findActive();
    }

    @GetMapping
    public List<OliveVarietyResponse> findAll() {
        return service.findAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OliveVarietyResponse create(@Valid @RequestBody OliveVarietyRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public OliveVarietyResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody OliveVarietyRequest request) {
        return service.update(id, request);
    }
}
