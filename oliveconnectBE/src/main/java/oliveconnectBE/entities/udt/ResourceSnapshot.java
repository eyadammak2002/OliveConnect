package oliveconnectBE.entities.udt;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import oliveconnectBE.entities.enums.ResourceCategory;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.UserDefinedType;

import java.util.UUID;

/** Copie figée d'une ressource logistique affectée à une tournée (tracteur, benne, ouvrier…). */
@UserDefinedType("resource_snapshot")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResourceSnapshot {

    @Column("resource_id")
    private UUID resourceId;

    @Column("name_or_matricule")
    private String nameOrMatricule;

    private ResourceCategory category;
}
