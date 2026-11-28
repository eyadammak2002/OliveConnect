package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Partition (pressoir, jour) : toutes les réceptions d'un pressoir pour une journée, la plus récente d'abord. */
@PrimaryKeyClass
public class ReceiptByMillDayKey implements Serializable {

    @PrimaryKeyColumn(name = "mill_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private UUID millId;

    @PrimaryKeyColumn(name = "receipt_day", ordinal = 1, type = PrimaryKeyType.PARTITIONED)
    private LocalDate receiptDay;

    @PrimaryKeyColumn(name = "received_at", ordinal = 2, ordering = Ordering.DESCENDING)
    private Instant receivedAt;

    @PrimaryKeyColumn(name = "receipt_id", ordinal = 3)
    private UUID receiptId;

    public ReceiptByMillDayKey() { }

    public ReceiptByMillDayKey(UUID millId, LocalDate receiptDay, Instant receivedAt, UUID receiptId) {
        this.millId = millId;
        this.receiptDay = receiptDay;
        this.receivedAt = receivedAt;
        this.receiptId = receiptId;
    }

    public UUID getMillId() { return millId; }
    public void setMillId(UUID millId) { this.millId = millId; }
    public LocalDate getReceiptDay() { return receiptDay; }
    public void setReceiptDay(LocalDate receiptDay) { this.receiptDay = receiptDay; }
    public Instant getReceivedAt() { return receivedAt; }
    public void setReceivedAt(Instant receivedAt) { this.receivedAt = receivedAt; }
    public UUID getReceiptId() { return receiptId; }
    public void setReceiptId(UUID receiptId) { this.receiptId = receiptId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ReceiptByMillDayKey other)) return false;
        return Objects.equals(millId, other.millId) && Objects.equals(receiptDay, other.receiptDay)
                && Objects.equals(receivedAt, other.receivedAt) && Objects.equals(receiptId, other.receiptId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(millId, receiptDay, receivedAt, receiptId);
    }
}
