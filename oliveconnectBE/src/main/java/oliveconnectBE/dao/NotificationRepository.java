package oliveconnectBE.dao;

import oliveconnectBE.entities.Notification;
import oliveconnectBE.entities.NotificationKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends CassandraRepository<Notification, NotificationKey> {

    @Query("SELECT * FROM notifications WHERE user_id = ?0")
    List<Notification> findByUserId(UUID userId);
}