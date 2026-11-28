package oliveconnectBE.dao;

import oliveconnectBE.entities.WeatherSnapshot;
import oliveconnectBE.entities.WeatherSnapshotKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface WeatherSnapshotRepository extends CassandraRepository<WeatherSnapshot, WeatherSnapshotKey> {

    @Query("SELECT * FROM weather_data WHERE orchard_id = ?0 LIMIT 1")
    Optional<WeatherSnapshot> findLatestByOrchardId(UUID orchardId);
}
