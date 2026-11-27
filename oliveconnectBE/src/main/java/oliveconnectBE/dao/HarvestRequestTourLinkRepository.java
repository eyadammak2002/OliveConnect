package oliveconnectBE.dao;

import oliveconnectBE.entities.HarvestRequestTourLink;
import org.springframework.data.cassandra.repository.CassandraRepository;

import java.util.UUID;

public interface HarvestRequestTourLinkRepository extends CassandraRepository<HarvestRequestTourLink, UUID> { }