package oliveconnectBE.dao;

import oliveconnectBE.entities.BusinessEventByDay;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface BusinessEventByDayRepository extends CassandraRepository<BusinessEventByDay, BusinessEventByDay.Key> {

    @Query("SELECT * FROM business_events_by_day WHERE event_day = ?0 LIMIT ?1")
    List<BusinessEventByDay> findByDay(LocalDate day, int limit);
}
