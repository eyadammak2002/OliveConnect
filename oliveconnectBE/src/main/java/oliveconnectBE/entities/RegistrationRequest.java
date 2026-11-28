package oliveconnectBE.entities;

import lombok.Data;
import lombok.NoArgsConstructor;
import oliveconnectBE.entities.enums.AgriculturalStatus;
import oliveconnectBE.entities.enums.RegistrationRequestStatus;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Demande d'adhésion. Fusion 1-1 avec l'ancienne table registration_request_details :
 * la demande et son détail sont toujours lus ensemble, une seule partition suffit.
 */
@Table("registration_requests")
@Data
@NoArgsConstructor
public class RegistrationRequest {

    @PrimaryKey
    private String email;

    @Column("full_name")
    private String fullName;

    @Column("requested_at")
    private Instant requestedAt;

    private RegistrationRequestStatus status;

    @Column("first_name")
    private String firstName;

    @Column("last_name")
    private String lastName;

    private String phone;

    @Column("agricultural_status")
    private AgriculturalStatus agriculturalStatus;

    @Column("farm_name")
    private String farmName;

    private String governorate;

    private String delegation;

    @Column("farm_address")
    private String farmAddress;

    @Column("total_area_hectares")
    private BigDecimal totalAreaHectares;

    @Column("orchard_count")
    private Integer orchardCount;

    @Column("olive_varieties")
    private String oliveVarieties;

    @Column("olive_tree_count")
    private Integer oliveTreeCount;

    @Column("supporting_document_key")
    private String supportingDocumentKey;
}
