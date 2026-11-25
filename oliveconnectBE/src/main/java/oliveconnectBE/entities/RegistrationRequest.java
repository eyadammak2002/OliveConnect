package oliveconnectBE.entities;

import oliveconnectBE.entities.enums.RegistrationRequestStatus;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;

@Table("registration_requests")
public class RegistrationRequest {

    @PrimaryKey
    private String email;

    @Column("full_name")
    private String fullName;

    @Column("requested_at")
    private Instant requestedAt;

    private RegistrationRequestStatus status;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public Instant getRequestedAt() { return requestedAt; }
    public void setRequestedAt(Instant requestedAt) { this.requestedAt = requestedAt; }
    public RegistrationRequestStatus getStatus() { return status; }
    public void setStatus(RegistrationRequestStatus status) { this.status = status; }
}
