package oliveconnectBE.dao;

import oliveconnectBE.entities.Equipment;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface EquipmentRepository extends CassandraRepository<Equipment, UUID> { }
