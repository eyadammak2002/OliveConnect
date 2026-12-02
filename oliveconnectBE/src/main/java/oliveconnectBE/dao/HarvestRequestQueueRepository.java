package oliveconnectBE.dao;

import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.HarvestRequestQueueKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.time.Instant;
import java.util.List;

public interface HarvestRequestQueueRepository extends CassandraRepository<HarvestRequestQueue, HarvestRequestQueueKey> {

    @Query("SELECT * FROM harvest_requests_queue WHERE scope = ?0")
    List<HarvestRequestQueue> findByScope(String scope);

    /** Plage sur la colonne de clustering created_at : une seule partition, sans ALLOW FILTERING. */
    @Query("SELECT * FROM harvest_requests_queue WHERE scope = ?0 AND created_at >= ?1 AND created_at < ?2")
    List<HarvestRequestQueue> findByScopeBetween(String scope, Instant from, Instant to);
}