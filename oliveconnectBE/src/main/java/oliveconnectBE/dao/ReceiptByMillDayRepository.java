package oliveconnectBE.dao;

import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.ReceiptByMillDayKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ReceiptByMillDayRepository extends CassandraRepository<ReceiptByMillDay, ReceiptByMillDayKey> {

    @Query("SELECT * FROM receipts_by_mill_day WHERE mill_id = ?0 AND receipt_day = ?1")
    List<ReceiptByMillDay> findByMillAndDay(UUID millId, LocalDate day);
}
