package oliveconnectBE.dao;

import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.ResourceKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;

public interface ResourceRepository extends CassandraRepository<Resource, ResourceKey> {

    /** Lecture d'une seule partition (aucun ALLOW FILTERING). */
    @Query("SELECT * FROM resources WHERE category = ?0")
    List<Resource> findByCategory(String category);

    /** Partition + index secondaire sur status (aucun ALLOW FILTERING). */
    @Query("SELECT * FROM resources WHERE category = ?0 AND status = ?1")
    List<Resource> findByCategoryAndStatus(String category, String status);
}
