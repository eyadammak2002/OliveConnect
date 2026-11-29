package oliveconnectBE.entities;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import oliveconnectBE.entities.enums.IncidentPriority;
import oliveconnectBE.entities.enums.IncidentStatus;
import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;
import org.springframework.data.cassandra.core.mapping.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * Incident terrain signalé par un chef d'équipe pendant une tournée, suivi ensuite par le responsable de collecte.
 * Volume faible : une seule partition « ALL », triée du plus récent au plus ancien.
 */
@Table("incidents")
@Data
@NoArgsConstructor
public class Incident {

    public static final String SCOPE = "ALL";

    @PrimaryKey
    private Key key;
    @Column("tour_id")
    private UUID tourId;
    @Column("tour_date")
    private Instant tourDate;
    @Column("request_id")
    private UUID requestId;
    @Column("orchard_name")
    private String orchardName;
    @Column("farmer_id")
    private UUID farmerId;
    @Column("reported_by")
    private UUID reportedBy;
    @Column("reported_by_name")
    private String reportedByName;
    private String type;
    private IncidentPriority priority;
    private IncidentStatus status;
    private String description;
    @Column("assignee_id")
    private UUID assigneeId;
    @Column("assignee_name")
    private String assigneeName;
    @Column("resolution_note")
    private String resolutionNote;
    @Column("updated_at")
    private Instant updatedAt;

    public UUID id() { return key == null ? null : key.getId(); }

    /** Copie superficielle, utilisée pour comparer l'état avant/après une modification. */
    public Incident copy() {
        Incident c = new Incident();
        c.key = key;
        c.tourId = tourId;
        c.tourDate = tourDate;
        c.requestId = requestId;
        c.orchardName = orchardName;
        c.farmerId = farmerId;
        c.reportedBy = reportedBy;
        c.reportedByName = reportedByName;
        c.type = type;
        c.priority = priority;
        c.status = status;
        c.description = description;
        c.assigneeId = assigneeId;
        c.assigneeName = assigneeName;
        c.resolutionNote = resolutionNote;
        c.updatedAt = updatedAt;
        return c;
    }

    @PrimaryKeyClass
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        @PrimaryKeyColumn(name = "scope", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
        private String scope;
        @PrimaryKeyColumn(name = "created_at", ordinal = 1, type = PrimaryKeyType.CLUSTERED, ordering = Ordering.DESCENDING)
        private Instant createdAt;
        @PrimaryKeyColumn(name = "id", ordinal = 2, type = PrimaryKeyType.CLUSTERED)
        private UUID id;
    }
}
