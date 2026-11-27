package oliveconnectBE.entities;

import oliveconnectBE.entities.enums.TourStatus;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Table("tours")
public class Tour {

    @PrimaryKey
    private UUID id;

    @Column("scheduled_date")
    private Instant scheduledDate;

    private TourStatus status;

    @Column("team_leader_id")
    private UUID teamLeaderId;

    @Column("created_by_manager_id")
    private UUID createdByManagerId;

    @Column("harvest_request_ids")
    private List<UUID> harvestRequestIds;

    @Column("tractor_id")
    private UUID tractorId;

    @Column("benne_ids")
    private List<UUID> benneIds;

    @Column("worker_ids")
    private List<UUID> workerIds;

    @Column("resources_summary")
    private String resourcesSummary;

    @Column("harvested_quantity_kg")
    private Integer harvestedQuantityKg;

    private String notes;

    @Column("created_at")
    private Instant createdAt;

    @Column("updated_at")
    private Instant updatedAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Instant getScheduledDate() { return scheduledDate; }
    public void setScheduledDate(Instant scheduledDate) { this.scheduledDate = scheduledDate; }
    public TourStatus getStatus() { return status; }
    public void setStatus(TourStatus status) { this.status = status; }
    public UUID getTeamLeaderId() { return teamLeaderId; }
    public void setTeamLeaderId(UUID teamLeaderId) { this.teamLeaderId = teamLeaderId; }
    public UUID getCreatedByManagerId() { return createdByManagerId; }
    public void setCreatedByManagerId(UUID createdByManagerId) { this.createdByManagerId = createdByManagerId; }
    public List<UUID> getHarvestRequestIds() { return harvestRequestIds; }
    public void setHarvestRequestIds(List<UUID> harvestRequestIds) { this.harvestRequestIds = harvestRequestIds; }
    public UUID getTractorId() { return tractorId; }
    public void setTractorId(UUID tractorId) { this.tractorId = tractorId; }
    public List<UUID> getBenneIds() { return benneIds; }
    public void setBenneIds(List<UUID> benneIds) { this.benneIds = benneIds; }
    public List<UUID> getWorkerIds() { return workerIds; }
    public void setWorkerIds(List<UUID> workerIds) { this.workerIds = workerIds; }
    public String getResourcesSummary() { return resourcesSummary; }
    public void setResourcesSummary(String resourcesSummary) { this.resourcesSummary = resourcesSummary; }
    public Integer getHarvestedQuantityKg() { return harvestedQuantityKg; }
    public void setHarvestedQuantityKg(Integer harvestedQuantityKg) { this.harvestedQuantityKg = harvestedQuantityKg; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}