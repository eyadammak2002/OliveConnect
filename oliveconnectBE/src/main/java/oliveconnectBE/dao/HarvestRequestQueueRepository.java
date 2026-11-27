package oliveconnectBE.dao;

import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.HarvestRequestQueueKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;

public interface HarvestRequestQueueRepository extends CassandraRepository<HarvestRequestQueue, HarvestRequestQueueKey> {

    @Query("SELECT * FROM harvest_requests_queue WHERE scope = ?0")
    List<HarvestRequestQueue> findByScope(String scope);
}