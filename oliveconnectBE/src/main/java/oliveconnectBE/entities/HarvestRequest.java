package oliveconnectBE.entities;

import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Table("harvest_requests")
public class HarvestRequest {

    @PrimaryKey
    private HarvestRequestKey key;

    @Column("orchard_id")
    private UUID orchardId;

    @Column("request_type")
    private HarvestRequestType requestType;

    private HarvestRequestStatus status;

    @Column("preferred_date")
    private LocalDate preferredDate;

    @Column("estimated_quantity_kg")
    private Integer estimatedQuantityKg;

    private String notes;

    @Column("created_at")
    private Instant createdAt;

    @Column("updated_at")
    private Instant updatedAt;

    public HarvestRequestKey getKey() { return key; }
    public void setKey(HarvestRequestKey key) { this.key = key; }
    public UUID getOrchardId() { return orchardId; }
    public void setOrchardId(UUID orchardId) { this.orchardId = orchardId; }
    public HarvestRequestType getRequestType() { return requestType; }
    public void setRequestType(HarvestRequestType requestType) { this.requestType = requestType; }
    public HarvestRequestStatus getStatus() { return status; }
    public void setStatus(HarvestRequestStatus status) { this.status = status; }
    public LocalDate getPreferredDate() { return preferredDate; }
    public void setPreferredDate(LocalDate preferredDate) { this.preferredDate = preferredDate; }
    public Integer getEstimatedQuantityKg() { return estimatedQuantityKg; }
    public void setEstimatedQuantityKg(Integer estimatedQuantityKg) { this.estimatedQuantityKg = estimatedQuantityKg; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
