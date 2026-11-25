package oliveconnectBE.dao;

import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface OrchardRepository extends CassandraRepository<Orchard, OrchardKey> {

    @Query("SELECT * FROM orchards WHERE farmer_id = ?0")
    List<Orchard> findByFarmerId(UUID farmerId);

    @Query("SELECT COUNT(*) FROM orchards WHERE farmer_id = ?0")
    long countByFarmerId(UUID farmerId);
}
