package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Partition (tournée) : toutes les réceptions des bennes d'une tournée. */
@PrimaryKeyClass
public class ReceiptByTourKey implements Serializable {

    @PrimaryKeyColumn(name = "tour_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private UUID tourId;

    @PrimaryKeyColumn(name = "received_at", ordinal = 1, ordering = Ordering.DESCENDING)
    private Instant receivedAt;

    @PrimaryKeyColumn(name = "receipt_id", ordinal = 2)
    private UUID receiptId;

    public ReceiptByTourKey() { }

    public ReceiptByTourKey(UUID tourId, Instant receivedAt, UUID receiptId) {
        this.tourId = tourId;
        this.receivedAt = receivedAt;
        this.receiptId = receiptId;
    }

    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }
    public Instant getReceivedAt() { return receivedAt; }
    public void setReceivedAt(Instant receivedAt) { this.receivedAt = receivedAt; }
    public UUID getReceiptId() { return receiptId; }
    public void setReceiptId(UUID receiptId) { this.receiptId = receiptId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ReceiptByTourKey other)) return false;
        return Objects.equals(tourId, other.tourId) && Objects.equals(receivedAt, other.receivedAt)
                && Objects.equals(receiptId, other.receiptId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tourId, receivedAt, receiptId);
    }
}
