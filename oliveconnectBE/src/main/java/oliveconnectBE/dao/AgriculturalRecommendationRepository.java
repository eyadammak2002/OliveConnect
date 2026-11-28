package oliveconnectBE.dao;

import oliveconnectBE.entities.AgriculturalRecommendation;
import oliveconnectBE.entities.WeatherRecordKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface AgriculturalRecommendationRepository
        extends CassandraRepository<AgriculturalRecommendation, WeatherRecordKey> {

    @Query("SELECT * FROM agricultural_recommendations WHERE orchard_id = ?0")
    List<AgriculturalRecommendation> findByOrchardId(UUID orchardId);
}
