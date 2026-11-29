package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.config.ResourceRoles;
import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dto.ReceivableTourResponse;
import oliveconnectBE.dto.ReceiptRequest;
import oliveconnectBE.dto.ReceiptResponse;
import oliveconnectBE.service.interfaces.ReceiptService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/receipts")
@PreAuthorize(ResourceRoles.MILL_OPERATE)   // enregistrer une réception : responsable du pressoir uniquement
public class ReceiptController {

    private final ReceiptService receiptService;

    public ReceiptController(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    @PostMapping
    public ResponseEntity<ReceiptResponse> register(@Valid @RequestBody ReceiptRequest request,
                                                    Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(receiptService.register(request, currentUserId(authentication)));
    }

    /** Réceptions d'un pressoir pour une journée (aujourd'hui par défaut), la plus récente d'abord. */
    @GetMapping
    @PreAuthorize(ResourceRoles.MILL_READ)
    public List<ReceiptResponse> findByMillAndDay(@RequestParam UUID millId,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return receiptService.findByMillAndDay(millId, date != null ? date : LocalDate.now(ResourceTime.ZONE));
    }

    /** Réceptions des bennes d'une tournée. */
    @GetMapping("/by-tour/{tourId}")
    @PreAuthorize(ResourceRoles.MILL_READ)
    public List<ReceiptResponse> findByTour(@PathVariable UUID tourId) {
        return receiptService.findByTour(tourId);
    }

    /** Correction, validation, refus ou clôture de la réception d'une tournée. */
    @PatchMapping("/by-tour/{tourId}")
    public ReceiptResponse updateTourReceipt(@PathVariable UUID tourId,
                                             @Valid @RequestBody oliveconnectBE.dto.PressoirDtos.ReceiptUpdateRequest request,
                                             Authentication authentication) {
        return receiptService.updateTourReceipt(tourId, request, currentUserId(authentication));
    }

    /** Tournées démarrées ou terminées avec leurs bennes : alimente le formulaire de réception. */
    @GetMapping("/receivable-tours")
    @PreAuthorize(ResourceRoles.MILL_READ)
    public List<ReceivableTourResponse> findReceivableTours() {
        return receiptService.findReceivableTours();
    }

    private UUID currentUserId(Authentication authentication) {
        try {
            return UUID.fromString(authentication.getName());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}