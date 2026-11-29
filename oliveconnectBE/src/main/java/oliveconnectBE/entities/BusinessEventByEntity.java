package oliveconnectBE.entities;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.springframework.data.cassandra.core.cql.Ordering;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyClass;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;
import org.springframework.data.cassandra.core.mapping.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * Historique métier partitionné par objet (demande, tournée, verger…) : chronologie complète d'un objet.
 * Un événement est aussi copié dans la partition des objets liés (ex. la tournée d'une demande).
 */
@Table("business_events_by_entity")
@Data
@EqualsAndHashCode(callSuper = true)
public class BusinessEventByEntity extends BusinessEventRecord {

    @PrimaryKey
    private Key key;

    @PrimaryKeyClass
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        @PrimaryKeyColumn(name = "timeline_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
        private UUID timelineId;
        @PrimaryKeyColumn(name = "created_at", ordinal = 1, type = PrimaryKeyType.CLUSTERED, ordering = Ordering.DESCENDING)
        private Instant createdAt;
        @PrimaryKeyColumn(name = "event_id", ordinal = 2, type = PrimaryKeyType.CLUSTERED)
        private UUID eventId;
    }
}
