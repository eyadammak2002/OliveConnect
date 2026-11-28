package oliveconnectBE.dao;

import oliveconnectBE.entities.WeatherAlert;
import oliveconnectBE.entities.WeatherRecordKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface WeatherAlertRepository extends CassandraRepository<WeatherAlert, WeatherRecordKey> {

    @Query("SELECT * FROM weather_alerts WHERE orchard_id = ?0")
    List<WeatherAlert> findByOrchardId(UUID orchardId);
}
