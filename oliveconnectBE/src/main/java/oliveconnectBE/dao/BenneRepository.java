package oliveconnectBE.dao;

import java.util.UUID;

import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.stereotype.Repository;

import oliveconnectBE.entities.Benne;

@Repository
public interface BenneRepository extends CassandraRepository<Benne, UUID> {
}