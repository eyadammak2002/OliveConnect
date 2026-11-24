package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.util.UUID;

@Table("users_by_email")
public class UserByEmail {

    @PrimaryKey
    private String email;

    @Column("user_id")
    private UUID userId;

    public UserByEmail() {}
    public UserByEmail(String email, UUID userId) { this.email = email; this.userId = userId; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
}