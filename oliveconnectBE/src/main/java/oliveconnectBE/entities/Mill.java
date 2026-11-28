package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("mills")
public class Mill {

    @PrimaryKey
    private UUID id;

    private String name;

    private String location;

    /** Capacité nominale de traitement par jour (kg). */
    @Column("daily_capacity_kg")
    private double dailyCapacityKg;

    /** Capacité encore disponible (kg) : communiquée par le responsable, diminuée à chaque réception. */
    @Column("available_capacity_kg")
    private double availableCapacityKg;

    @Column("capacity_updated_at")
    private Instant capacityUpdatedAt;

    private boolean active;

    @Column("created_at")
    private Instant createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public double getDailyCapacityKg() { return dailyCapacityKg; }
    public void setDailyCapacityKg(double dailyCapacityKg) { this.dailyCapacityKg = dailyCapacityKg; }
    public double getAvailableCapacityKg() { return availableCapacityKg; }
    public void setAvailableCapacityKg(double availableCapacityKg) { this.availableCapacityKg = availableCapacityKg; }
    public Instant getCapacityUpdatedAt() { return capacityUpdatedAt; }
    public void setCapacityUpdatedAt(Instant capacityUpdatedAt) { this.capacityUpdatedAt = capacityUpdatedAt; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
