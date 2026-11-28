package oliveconnectBE.entities.udt;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import oliveconnectBE.entities.enums.DiagnosisStatus;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.UserDefinedType;

import java.time.Instant;
import java.util.UUID;

/** Résumé d'un diagnostic conservé dans le verger (motif Subset : 5 derniers uniquement). */
@UserDefinedType("alert_summary")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AlertSummary {

    @Column("diagnosis_id")
    private UUID diagnosisId;

    @Column("alert_type")
    private String alertType;

    private String description;

    @Column("created_at")
    private Instant createdAt;

    private DiagnosisStatus status;
}
