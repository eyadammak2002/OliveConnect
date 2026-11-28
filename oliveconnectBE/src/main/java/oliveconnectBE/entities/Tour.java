package oliveconnectBE.entities;

import lombok.Data;
import lombok.NoArgsConstructor;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.Frozen;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Tournée de référence, lue par identifiant. */
@Table("tours")
@Data
@NoArgsConstructor
public class Tour {

    @PrimaryKey
    private UUID id;

    @Column("scheduled_date")
    private Instant scheduledDate;

    private TourStatus status;

    @Column("team_leader_id")
    private UUID teamLeaderId;

    @Column("team_leader_name")
    private String teamLeaderName;

    @Column("created_by_manager_id")
    private UUID createdByManagerId;

    /** Étapes imbriquées (remplace la table de jointure harvest_request_tour_links). */
    private List<@Frozen TourStop> stops = new ArrayList<>();

    /** Ressources affectées, copiées depuis la table polymorphe resources. */
    @Column("assigned_resources")
    private List<@Frozen ResourceSnapshot> assignedResources = new ArrayList<>();

    /** Pressoir de destination (référence étendue : nom copié pour l'affichage). */
    @Column("pressoir_id")
    private UUID pressoirId;

    @Column("pressoir_name")
    private String pressoirName;

    @Column("resources_summary")
    private String resourcesSummary;

    @Column("harvested_quantity_kg")
    private Integer harvestedQuantityKg;

    private String notes;

    @Column("created_at")
    private Instant createdAt;

    @Column("updated_at")
    private Instant updatedAt;
}
