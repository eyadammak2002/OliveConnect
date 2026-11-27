package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.util.UUID;

@Table("harvest_request_tour_links")
public class HarvestRequestTourLink {

    @PrimaryKey
    @Column("request_id")
    private UUID requestId;

    @Column("farmer_id")
    private UUID farmerId;

    @Column("tour_id")
    private UUID tourId;

    public HarvestRequestTourLink() { }

    public HarvestRequestTourLink(UUID requestId, UUID farmerId, UUID tourId) {
        this.requestId = requestId;
        this.farmerId = farmerId;
        this.tourId = tourId;
    }

    public UUID getRequestId() { return requestId; }
    public void setRequestId(UUID requestId) { this.requestId = requestId; }
    public UUID getFarmerId() { return farmerId; }
    public void setFarmerId(UUID farmerId) { this.farmerId = farmerId; }
    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }
}