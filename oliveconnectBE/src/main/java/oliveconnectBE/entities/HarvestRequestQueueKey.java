package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@PrimaryKeyClass
public class HarvestRequestQueueKey implements Serializable {

    @PrimaryKeyColumn(name = "scope", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private String scope;

    @PrimaryKeyColumn(name = "created_at", ordinal = 1, type = PrimaryKeyType.CLUSTERED,
            ordering = Ordering.DESCENDING)
    private Instant createdAt;

    @PrimaryKeyColumn(name = "request_id", ordinal = 2, type = PrimaryKeyType.CLUSTERED)
    private UUID requestId;

    public HarvestRequestQueueKey() { }
    public HarvestRequestQueueKey(String scope, Instant createdAt, UUID requestId) {
        this.scope = scope;
        this.createdAt = createdAt;
        this.requestId = requestId;
    }
    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public UUID getRequestId() { return requestId; }
    public void setRequestId(UUID requestId) { this.requestId = requestId; }
}