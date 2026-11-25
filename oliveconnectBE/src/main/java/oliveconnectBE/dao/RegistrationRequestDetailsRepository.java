package oliveconnectBE.dao;

import oliveconnectBE.entities.RegistrationRequestDetails;
import org.springframework.data.cassandra.repository.CassandraRepository;

public interface RegistrationRequestDetailsRepository extends CassandraRepository<RegistrationRequestDetails, String> {
}
