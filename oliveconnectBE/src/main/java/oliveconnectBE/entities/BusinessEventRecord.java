package oliveconnectBE.entities;

import lombok.Data;
import org.springframework.data.cassandra.core.mapping.Column;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Colonnes communes aux deux tables d'historique métier (par jour et par objet). */
@Data
public abstract class BusinessEventRecord {

    @Column("entity_type")
    private String entityType;
    @Column("entity_id")
    private UUID entityId;
    @Column("event_type")
    private String eventType;
    @Column("old_status")
    private String oldStatus;
    @Column("new_status")
    private String newStatus;
    @Column("actor_id")
    private UUID actorId;
    @Column("actor_role")
    private String actorRole;
    @Column("actor_name")
    private String actorName;
    private String title;
    private String description;
    @Column("reference_id")
    private UUID referenceId;
    @Column("related_ids")
    private Set<UUID> relatedIds = new HashSet<>();
    private Map<String, String> metadata = new HashMap<>();
}
