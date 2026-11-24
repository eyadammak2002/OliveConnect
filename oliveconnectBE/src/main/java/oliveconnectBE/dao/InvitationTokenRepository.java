package oliveconnectBE.dao;

import oliveconnectBE.entities.InvitationToken;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

public interface InvitationTokenRepository extends CassandraRepository<InvitationToken, String> {

    @Query("UPDATE invitation_tokens SET used = true WHERE token_hash = ?0 IF used = false")
    boolean markAsUsedIfUnused(String tokenHash);
}
