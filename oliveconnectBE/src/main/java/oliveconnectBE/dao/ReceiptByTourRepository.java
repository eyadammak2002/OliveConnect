package oliveconnectBE.dao;

import oliveconnectBE.entities.ReceiptByTour;
import oliveconnectBE.entities.ReceiptByTourKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface ReceiptByTourRepository extends CassandraRepository<ReceiptByTour, ReceiptByTourKey> {

    @Query("SELECT * FROM receipts_by_tour WHERE tour_id = ?0")
    List<ReceiptByTour> findByTour(UUID tourId);
}
