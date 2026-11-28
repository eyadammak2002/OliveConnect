package oliveconnectBE.dao;

import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;

public interface TourAllRepository extends CassandraRepository<TourAll, TourAllKey> {

    @Query("SELECT * FROM tours_all WHERE scope = ?0")
    List<TourAll> findByScope(String scope);
}