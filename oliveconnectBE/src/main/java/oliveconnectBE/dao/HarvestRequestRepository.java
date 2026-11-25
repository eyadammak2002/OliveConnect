package oliveconnectBE.dao;

import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface HarvestRequestRepository extends CassandraRepository<HarvestRequest, HarvestRequestKey> {

    @Query("SELECT * FROM harvest_requests WHERE farmer_id = ?0")
    List<HarvestRequest> findByFarmerId(UUID farmerId);
}
