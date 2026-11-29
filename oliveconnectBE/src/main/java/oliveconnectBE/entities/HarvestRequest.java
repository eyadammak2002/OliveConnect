package oliveconnectBE.entities;

import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.TourStatus;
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

    /** Heure de début du créneau d'1 h souhaité (8 à 16, soit 08:00-09:00 … 16:00-17:00). */
    @Column("preferred_hour")
    private Integer preferredHour;

    @Column("estimated_quantity_kg")
    private Integer estimatedQuantityKg;

    private String notes;

    @Column("urgency_reason")
    private String urgencyReason;

    @Column("tour_id")
    private UUID tourId;

    @Column("scheduled_date")
    private Instant scheduledDate;

    @Column("tour_status")
    private TourStatus tourStatus;

    @Column("rejection_reason")
    private String rejectionReason;

    // Référence étendue : attributs stables copiés depuis users / orchards (aucune jointure à la lecture).
    @Column("farmer_name")
    private String farmerName;

    @Column("orchard_name")
    private String orchardName;

    @Column("olive_variety_name")
    private String oliveVarietyName;

    private Double latitude;

    private Double longitude;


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
    public Integer getPreferredHour() { return preferredHour; }
    public void setPreferredHour(Integer preferredHour) { this.preferredHour = preferredHour; }
    public LocalDate getPreferredDate() { return preferredDate; }
    public void setPreferredDate(LocalDate preferredDate) { this.preferredDate = preferredDate; }
    public Integer getEstimatedQuantityKg() { return estimatedQuantityKg; }
    public void setEstimatedQuantityKg(Integer estimatedQuantityKg) { this.estimatedQuantityKg = estimatedQuantityKg; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getUrgencyReason() { return urgencyReason; }
    public void setUrgencyReason(String urgencyReason) { this.urgencyReason = urgencyReason; }
    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }
    public Instant getScheduledDate() { return scheduledDate; }
    public void setScheduledDate(Instant scheduledDate) { this.scheduledDate = scheduledDate; }
    public TourStatus getTourStatus() { return tourStatus; }
    public void setTourStatus(TourStatus tourStatus) { this.tourStatus = tourStatus; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public String getFarmerName() { return farmerName; }
    public void setFarmerName(String farmerName) { this.farmerName = farmerName; }

    public String getOrchardName() { return orchardName; }
    public void setOrchardName(String orchardName) { this.orchardName = orchardName; }

    public String getOliveVarietyName() { return oliveVarietyName; }
    public void setOliveVarietyName(String oliveVarietyName) { this.oliveVarietyName = oliveVarietyName; }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }

    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
}
