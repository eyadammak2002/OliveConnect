
package oliveconnectBE.dao;

import oliveconnectBE.entities.Tractor;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface TractorRepository
        extends CassandraRepository<Tractor, UUID> {
}
