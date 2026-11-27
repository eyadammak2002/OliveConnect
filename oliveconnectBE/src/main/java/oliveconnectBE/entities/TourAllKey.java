package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@PrimaryKeyClass
public class TourAllKey implements Serializable {

    @PrimaryKeyColumn(name = "scope", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private String scope;

    @PrimaryKeyColumn(name = "scheduled_date", ordinal = 1, type = PrimaryKeyType.CLUSTERED,
            ordering = Ordering.ASCENDING)
    private Instant scheduledDate;

    @PrimaryKeyColumn(name = "tour_id", ordinal = 2, type = PrimaryKeyType.CLUSTERED)
    private UUID tourId;

    public TourAllKey() { }

    public TourAllKey(String scope, Instant scheduledDate, UUID tourId) {
        this.scope = scope;
        this.scheduledDate = scheduledDate;
        this.tourId = tourId;
    }

    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public Instant getScheduledDate() { return scheduledDate; }
    public void setScheduledDate(Instant scheduledDate) { this.scheduledDate = scheduledDate; }
    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }
}