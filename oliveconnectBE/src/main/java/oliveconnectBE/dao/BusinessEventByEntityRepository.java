package oliveconnectBE.dao;

import oliveconnectBE.entities.BusinessEventByEntity;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface BusinessEventByEntityRepository
        extends CassandraRepository<BusinessEventByEntity, BusinessEventByEntity.Key> {

    @Query("SELECT * FROM business_events_by_entity WHERE timeline_id = ?0 LIMIT ?1")
    List<BusinessEventByEntity> findTimeline(UUID timelineId, int limit);
}
