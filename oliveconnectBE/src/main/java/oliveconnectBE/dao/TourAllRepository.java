package oliveconnectBE.dao;

import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.TourAllKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.time.Instant;
import java.util.List;

public interface TourAllRepository extends CassandraRepository<TourAll, TourAllKey> {

    @Query("SELECT * FROM tours_all WHERE scope = ?0")
    List<TourAll> findByScope(String scope);

    /** Plage sur la colonne de clustering scheduled_date : une seule partition, sans ALLOW FILTERING. */
    @Query("SELECT * FROM tours_all WHERE scope = ?0 AND scheduled_date >= ?1 AND scheduled_date < ?2")
    List<TourAll> findByScopeBetween(String scope, Instant from, Instant to);
}