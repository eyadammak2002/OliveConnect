package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;

import java.io.Serializable;
import java.util.UUID;

@PrimaryKeyClass
public class HarvestRequestKey implements Serializable {

    @PrimaryKeyColumn(name = "farmer_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private UUID farmerId;

    @PrimaryKeyColumn(name = "id", ordinal = 1, type = PrimaryKeyType.CLUSTERED, ordering = Ordering.DESCENDING)
    private UUID id;

    public HarvestRequestKey() {}

    public HarvestRequestKey(UUID farmerId, UUID id) {
        this.farmerId = farmerId;
        this.id = id;
    }

    public UUID getFarmerId() { return farmerId; }
    public void setFarmerId(UUID farmerId) { this.farmerId = farmerId; }
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
}
