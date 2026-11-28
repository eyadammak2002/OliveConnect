package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@PrimaryKeyClass
public class WeatherSnapshotKey implements Serializable {

    @PrimaryKeyColumn(name = "orchard_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private UUID orchardId;

    @PrimaryKeyColumn(name = "captured_at", ordinal = 1, type = PrimaryKeyType.CLUSTERED,
            ordering = Ordering.DESCENDING)
    private Instant capturedAt;

    public WeatherSnapshotKey() {}

    public WeatherSnapshotKey(UUID orchardId, Instant capturedAt) {
        this.orchardId = orchardId;
        this.capturedAt = capturedAt;
    }

    public UUID getOrchardId() { return orchardId; }
    public void setOrchardId(UUID orchardId) { this.orchardId = orchardId; }
    public Instant getCapturedAt() { return capturedAt; }
    public void setCapturedAt(Instant capturedAt) { this.capturedAt = capturedAt; }
}
