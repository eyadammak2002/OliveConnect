package oliveconnectBE.entities.udt;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.UserDefinedType;

import java.util.UUID;

/**
 * Étape d'une tournée, imbriquée dans les tables de tournées (remplace la table de jointure
 * harvest_request_tour_links). Contient une copie des attributs stables de la demande pour
 * afficher l'itinéraire sans jointure applicative.
 */
@UserDefinedType("tour_stop")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TourStop {

    @Column("request_id")
    private UUID requestId;

    @Column("orchard_id")
    private UUID orchardId;

    @Column("orchard_name")
    private String orchardName;

    @Column("farmer_name")
    private String farmerName;

    private Double latitude;

    private Double longitude;

    @Column("estimated_quantity")
    private Double estimatedQuantity;

    @Column("harvested_quantity")
    private Double harvestedQuantity;

    private HarvestRequestStatus status;

    @Column("stop_order")
    private Integer stopOrder;
}
