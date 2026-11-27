package oliveconnectBE.dao;

import oliveconnectBE.entities.Tour;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface TourRepository extends CassandraRepository<Tour, UUID> { }