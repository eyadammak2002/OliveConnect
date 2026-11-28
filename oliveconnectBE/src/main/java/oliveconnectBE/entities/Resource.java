package oliveconnectBE.entities;

import lombok.Data;
import lombok.NoArgsConstructor;
import oliveconnectBE.entities.enums.ResourceCategory;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.Indexed;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Table polymorphe des ressources logistiques (remplace bennes, tractors, workers, equipment).
 * Les propriétés propres à chaque catégorie sont stockées dans {@link #attributes}
 * (voir {@link ResourceAttributes}).
 */
@Table("resources")
@Data
@NoArgsConstructor
public class Resource {

    public static final String STATUS_AVAILABLE = "AVAILABLE";
    public static final String STATUS_IN_TOUR = "IN_TOUR";
    public static final String STATUS_MAINTENANCE = "MAINTENANCE";
    public static final String STATUS_UNAVAILABLE = "UNAVAILABLE";

    @PrimaryKey
    private ResourceKey key;

    @Column("name_or_matricule")
    private String nameOrMatricule;

    /** Index secondaire : filtré avec la clé de partition (category), jamais seul. */
    @Indexed
    private String status;

    private Map<String, String> attributes = new HashMap<>();

    @Column("created_at")
    private Instant createdAt;

    public Resource(ResourceCategory category, UUID id) {
        this.key = new ResourceKey(category, id);
    }

    /** Identifiant de la ressource (nom non-bean pour ne pas être mappé comme colonne). */
    public UUID resourceId() {
        return key == null ? null : key.getId();
    }

    public ResourceCategory category() {
        return key == null ? null : key.getCategory();
    }

    public boolean available() {
        return STATUS_AVAILABLE.equals(status);
    }

    public String attribute(String name) {
        return attributes == null ? null : attributes.get(name);
    }

    public void putAttribute(String name, Object value) {
        if (attributes == null) {
            attributes = new HashMap<>();
        }
        if (value == null) {
            attributes.remove(name);
        } else {
            attributes.put(name, value.toString());
        }
    }
}
