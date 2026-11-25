package oliveconnectBE.dao;

import oliveconnectBE.entities.RegistrationRequest;
import org.springframework.data.cassandra.repository.CassandraRepository;

public interface RegistrationRequestRepository extends CassandraRepository<RegistrationRequest, String> {
}
