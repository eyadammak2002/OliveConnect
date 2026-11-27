package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.config.ResourceRoles;
import oliveconnectBE.dto.EquipmentRequest;
import oliveconnectBE.dto.EquipmentResponse;
import oliveconnectBE.dto.EquipmentRestockRequest;
import oliveconnectBE.entities.enums.EquipmentType;
import oliveconnectBE.service.interfaces.EquipmentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/equipment")
@PreAuthorize(ResourceRoles.MANAGE)   // écriture et approvisionnement : responsable logistique et admin
public class EquipmentController {

    private final EquipmentService equipmentService;

    public EquipmentController(EquipmentService equipmentService) {
        this.equipmentService = equipmentService;
    }

    @PostMapping
    public ResponseEntity<EquipmentResponse> create(@Valid @RequestBody EquipmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(equipmentService.create(request));
    }

    @GetMapping
    @PreAuthorize(ResourceRoles.READ)
    public List<EquipmentResponse> findAll(@RequestParam(required = false) EquipmentType type,
                                           @RequestParam(defaultValue = "false") boolean lowStock) {
        return equipmentService.findAll(type, lowStock);
    }

    @GetMapping("/{id}")
    @PreAuthorize(ResourceRoles.READ)
    public EquipmentResponse findById(@PathVariable UUID id) { return equipmentService.findById(id); }

    @PutMapping("/{id}")
    public EquipmentResponse update(@PathVariable UUID id, @Valid @RequestBody EquipmentRequest request) {
        return equipmentService.update(id, request);
    }

    @PostMapping("/{id}/restock")
    public EquipmentResponse restock(@PathVariable UUID id, @Valid @RequestBody EquipmentRestockRequest request) {
        return equipmentService.restock(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        equipmentService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
