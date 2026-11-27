package oliveconnectBE.entities;

import oliveconnectBE.entities.enums.EquipmentType;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("equipment")
public class Equipment {

    @PrimaryKey
    private UUID id;

    private EquipmentType type;

    private String reference;

    /** Quantité totale en stock (nombre de filets, de vibrateurs...). */
    private int quantity;

    /** Une alerte de stock bas est signalée quand quantity <= lowStockThreshold. */
    @Column("low_stock_threshold")
    private int lowStockThreshold;

    @Column("last_restocked_at")
    private Instant lastRestockedAt;

    @Column("created_at")
    private Instant createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public EquipmentType getType() { return type; }
    public void setType(EquipmentType type) { this.type = type; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public int getLowStockThreshold() { return lowStockThreshold; }
    public void setLowStockThreshold(int lowStockThreshold) { this.lowStockThreshold = lowStockThreshold; }
    public Instant getLastRestockedAt() { return lastRestockedAt; }
    public void setLastRestockedAt(Instant lastRestockedAt) { this.lastRestockedAt = lastRestockedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
