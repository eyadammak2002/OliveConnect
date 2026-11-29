package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.config.ResourceRoles;
import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dto.MillCapacityRequest;
import oliveconnectBE.dto.MillDaySummary;
import oliveconnectBE.dto.MillRequest;
import oliveconnectBE.dto.MillResponse;
import oliveconnectBE.service.interfaces.MillService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/mills")
@PreAuthorize(ResourceRoles.MILL_MANAGE)   // par défaut : fiche du pressoir (admin et responsable du pressoir)
public class MillController {

    private final MillService millService;
    private final oliveconnectBE.service.interfaces.ReceiptService receiptService;

    public MillController(MillService millService, oliveconnectBE.service.interfaces.ReceiptService receiptService) {
        this.millService = millService;
        this.receiptService = receiptService;
    }

    /** Liste des pressoirs : capacité et tournées affectées à chacun. */
    @GetMapping("/overview")
    @PreAuthorize(ResourceRoles.MILL_READ)
    public List<oliveconnectBE.dto.PressoirDtos.PressoirOverview> overview() {
        return receiptService.pressoirOverview();
    }

    @PostMapping
    public ResponseEntity<MillResponse> create(@Valid @RequestBody MillRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(millService.create(request));
    }

    @GetMapping
    @PreAuthorize(ResourceRoles.MILL_READ)
    public List<MillResponse> findAll() { return millService.findAll(); }

    @GetMapping("/{id}")
    @PreAuthorize(ResourceRoles.MILL_READ)
    public MillResponse findById(@PathVariable UUID id) { return millService.findById(id); }

    @PutMapping("/{id}")
    public MillResponse update(@PathVariable UUID id, @Valid @RequestBody MillRequest request) {
        return millService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        millService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** Le responsable du pressoir communique la capacité de traitement disponible. */
    @PutMapping("/{id}/capacity")
    @PreAuthorize(ResourceRoles.MILL_OPERATE)
    public MillResponse updateCapacity(@PathVariable UUID id, @Valid @RequestBody MillCapacityRequest request) {
        return millService.updateCapacity(id, request);
    }

    /** Bilan d'une journée (aujourd'hui par défaut) : réceptions, poids total, poids par qualité, capacité. */
    @GetMapping("/{id}/summary")
    @PreAuthorize(ResourceRoles.MILL_READ)
    public MillDaySummary summary(@PathVariable UUID id,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return millService.summary(id, date != null ? date : LocalDate.now(ResourceTime.ZONE));
    }
}
