package oliveconnectBE.dao;

import oliveconnectBE.entities.OliveVariety;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface OliveVarietyRepository extends CassandraRepository<OliveVariety, UUID> {
}
