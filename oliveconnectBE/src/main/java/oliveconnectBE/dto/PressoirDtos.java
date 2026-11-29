package oliveconnectBE.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.TourStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Vue « Liste des pressoirs » et réception d'une tournée par le responsable du pressoir. */
public final class PressoirDtos {
    private PressoirDtos() { }

    /** Un pressoir avec sa capacité et les tournées qui lui sont affectées. */
    public record PressoirOverview(UUID id, String name, String location, double dailyCapacityKg,
                                   double availableCapacityKg, boolean active, List<PressoirTour> tours) { }

    /**
     * Une tournée destinée au pressoir.
     * @param received      true si la réception a déjà été enregistrée pour cette tournée
     * @param benneFillRate poids reçu / capacité totale des bennes de la tournée (null si inconnu)
     */
    public record PressoirTour(UUID tourId, Instant scheduledDate, String teamLeaderName, double estimatedKg,
                               Integer harvestedKg, double receivedKg, Double benneFillRate,
                               TourStatus status, boolean received,
                               oliveconnectBE.entities.enums.ReceiptStatus receiptStatus, String receiptStatusReason,
                               ReceiptQuality receiptQuality, Double receiptAcidity) { }

    /** Action du responsable du pressoir sur une réception existante. */
    public enum ReceiptAction { UPDATE, VALIDATE, REFUSE, CLOSE }

    /**
     * Modification d'une réception (par tournée) : correction des valeurs pesées (UPDATE), validation,
     * refus motivé ou clôture. Les champs de pesée ne sont lus que pour UPDATE.
     */
    public record ReceiptUpdateRequest(
            @NotNull ReceiptAction action,
            @DecimalMin(value = "0.0", inclusive = false) Double weightKg,
            ReceiptQuality quality,
            @DecimalMin("0.0") @DecimalMax("100.0") Double acidityPercent,
            @Size(max = 500) String notes,
            @Size(max = 500) String reason) { }

    /** Réception d'une tournée au pressoir (poids réel, qualité, capacité restante). */
    public record PressoirReceptionRequest(
            @NotNull @DecimalMin(value = "0.0", inclusive = false) Double weightKg,
            @NotNull ReceiptQuality quality,
            @DecimalMin("0.0") @DecimalMax("100.0") Double acidityPercent,
            @Size(max = 500) String notes,
            @PositiveOrZero Double availableCapacityKg) { }
}
