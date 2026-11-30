package oliveconnectBE.entities;

import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.ReceiptStatus;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("receipts_by_tour")
public class ReceiptByTour {

    @PrimaryKey
    private ReceiptByTourKey key;

    @Column("mill_id")
    private UUID millId;

    @Column("benne_reference")
    private String benneReference;

    @Column("weight_kg")
    private double weightKg;

    private ReceiptQuality quality;

    @Column("acidity_percent")
    private Double acidityPercent;

    private String notes;

    @Column("received_by")
    private UUID receivedBy;

    private ReceiptStatus status;

    @Column("status_reason")
    private String statusReason;

    @Column("updated_at")
    private Instant updatedAt;

    @Column("updated_by")
    private UUID updatedBy;

    /** Statut effectif (les réceptions antérieures au cycle de vie sont « réceptionnées »). */
    public ReceiptStatus effectiveStatus() { return status == null ? ReceiptStatus.RECEIVED : status; }

    /**
     * Livraison acceptée par le pressoir : réception validée, ou clôturée après validation.
     * Un refus exige toujours un motif, qu'une validation efface : une réception clôturée sans motif était validée.
     */
    public boolean deliveryValidated() {
        ReceiptStatus current = effectiveStatus();
        return current == ReceiptStatus.VALIDATED
                || (current == ReceiptStatus.CLOSED && (statusReason == null || statusReason.isBlank()));
    }
    public ReceiptStatus getStatus() { return status; }
    public void setStatus(ReceiptStatus status) { this.status = status; }
    public String getStatusReason() { return statusReason; }
    public void setStatusReason(String statusReason) { this.statusReason = statusReason; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public UUID getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(UUID updatedBy) { this.updatedBy = updatedBy; }

    public ReceiptByTourKey getKey() { return key; }
    public void setKey(ReceiptByTourKey key) { this.key = key; }
    public UUID getMillId() { return millId; }
    public void setMillId(UUID millId) { this.millId = millId; }
    public String getBenneReference() { return benneReference; }
    public void setBenneReference(String benneReference) { this.benneReference = benneReference; }
    public double getWeightKg() { return weightKg; }
    public void setWeightKg(double weightKg) { this.weightKg = weightKg; }
    public ReceiptQuality getQuality() { return quality; }
    public void setQuality(ReceiptQuality quality) { this.quality = quality; }
    public Double getAcidityPercent() { return acidityPercent; }
    public void setAcidityPercent(Double acidityPercent) { this.acidityPercent = acidityPercent; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public UUID getReceivedBy() { return receivedBy; }
    public void setReceivedBy(UUID receivedBy) { this.receivedBy = receivedBy; }
}
