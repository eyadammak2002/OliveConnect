package oliveconnectBE.dao;

import oliveconnectBE.entities.Incident;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;

public interface IncidentRepository extends CassandraRepository<Incident, Incident.Key> {

    @Query("SELECT * FROM incidents WHERE scope = ?0")
    List<Incident> findByScope(String scope);
}
