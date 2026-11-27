package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.util.UUID;

@Table("harvest_request_lookup")
public class HarvestRequestLookup {

    @PrimaryKey
    private UUID requestId;
    private UUID farmerId;

    public HarvestRequestLookup() { }
    public HarvestRequestLookup(UUID requestId, UUID farmerId) {
        this.requestId = requestId;
        this.farmerId = farmerId;
    }
    public UUID getRequestId() { return requestId; }
    public void setRequestId(UUID requestId) { this.requestId = requestId; }
    public UUID getFarmerId() { return farmerId; }
    public void setFarmerId(UUID farmerId) { this.farmerId = farmerId; }
}