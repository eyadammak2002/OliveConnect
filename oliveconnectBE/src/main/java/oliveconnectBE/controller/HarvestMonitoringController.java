package oliveconnectBE.controller;

import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestMonitoringResponse;
import oliveconnectBE.service.interfaces.HarvestMonitoringService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Suivi des récoltes de la coopérative (administrateur). */
@RestController
@RequestMapping("/api/harvest-monitoring")
public class HarvestMonitoringController {

    private final HarvestMonitoringService service;

    public HarvestMonitoringController(HarvestMonitoringService service) {
        this.service = service;
    }

    /** Dates locales incluses (YYYY-MM-DD) ; sans dates : saison en cours. */
    @GetMapping
    public HarvestMonitoringResponse monitoring(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Granularity granularity) {
        return service.monitoring(from, to, granularity);
    }
}
