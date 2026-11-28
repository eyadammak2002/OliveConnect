package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;

import java.io.Serializable;
import java.util.UUID;

@PrimaryKeyClass
public class WeatherRecordKey implements Serializable {

    @PrimaryKeyColumn(name = "orchard_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private UUID orchardId;

    @PrimaryKeyColumn(name = "record_id", ordinal = 1, type = PrimaryKeyType.CLUSTERED)
    private UUID recordId;

    public WeatherRecordKey() {}

    public WeatherRecordKey(UUID orchardId, UUID recordId) {
        this.orchardId = orchardId;
        this.recordId = recordId;
    }

    public UUID getOrchardId() { return orchardId; }
    public void setOrchardId(UUID orchardId) { this.orchardId = orchardId; }
    public UUID getRecordId() { return recordId; }
    public void setRecordId(UUID recordId) { this.recordId = recordId; }
}
