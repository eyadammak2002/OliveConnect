package oliveconnectBE.controller;

import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionSupervisionResponse;
import oliveconnectBE.service.interfaces.CollectionSupervisionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Supervision des collectes de la coopérative (administrateur). */
@RestController
@RequestMapping("/api/collection-supervision")
public class CollectionSupervisionController {

    private final CollectionSupervisionService service;

    public CollectionSupervisionController(CollectionSupervisionService service) {
        this.service = service;
    }

    /** Période glissante de {@code days} jours se terminant aujourd'hui (7, 30 ou 90 côté interface). */
    @GetMapping
    public CollectionSupervisionResponse supervision(@RequestParam(defaultValue = "7") int days) {
        return service.supervision(days);
    }
}
