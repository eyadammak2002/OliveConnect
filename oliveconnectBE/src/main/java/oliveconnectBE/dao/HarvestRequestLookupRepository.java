package oliveconnectBE.dao;

import oliveconnectBE.entities.HarvestRequestLookup;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface HarvestRequestLookupRepository extends CassandraRepository<HarvestRequestLookup, UUID> { }