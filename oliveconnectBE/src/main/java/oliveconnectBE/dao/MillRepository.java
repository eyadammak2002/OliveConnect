package oliveconnectBE.dao;

import oliveconnectBE.entities.Mill;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface MillRepository extends CassandraRepository<Mill, UUID> { }
