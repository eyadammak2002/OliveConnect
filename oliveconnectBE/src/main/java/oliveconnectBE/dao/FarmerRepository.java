package oliveconnectBE.dao;

import oliveconnectBE.entities.Farmer;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface FarmerRepository extends CassandraRepository<Farmer, UUID> {
}
