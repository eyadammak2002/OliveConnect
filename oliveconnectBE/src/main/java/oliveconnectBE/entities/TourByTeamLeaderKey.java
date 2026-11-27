package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@PrimaryKeyClass
public class TourByTeamLeaderKey implements Serializable {

    @PrimaryKeyColumn(name = "team_leader_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private UUID teamLeaderId;

    @PrimaryKeyColumn(name = "scheduled_date", ordinal = 1, type = PrimaryKeyType.CLUSTERED,
            ordering = Ordering.ASCENDING)
    private Instant scheduledDate;

    @PrimaryKeyColumn(name = "tour_id", ordinal = 2, type = PrimaryKeyType.CLUSTERED)
    private UUID tourId;

    public TourByTeamLeaderKey() { }

    public TourByTeamLeaderKey(UUID teamLeaderId, Instant scheduledDate, UUID tourId) {
        this.teamLeaderId = teamLeaderId;
        this.scheduledDate = scheduledDate;
        this.tourId = tourId;
    }

    public UUID getTeamLeaderId() { return teamLeaderId; }
    public void setTeamLeaderId(UUID teamLeaderId) { this.teamLeaderId = teamLeaderId; }
    public Instant getScheduledDate() { return scheduledDate; }
    public void setScheduledDate(Instant scheduledDate) { this.scheduledDate = scheduledDate; }
    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }
}