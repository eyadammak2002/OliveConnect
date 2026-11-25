package oliveconnectBE.dao;

import oliveconnectBE.entities.Worker;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface WorkerRepository extends CassandraRepository<Worker, UUID> { }
