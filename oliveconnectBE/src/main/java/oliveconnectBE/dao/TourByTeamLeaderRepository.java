package oliveconnectBE.dao;

import oliveconnectBE.entities.TourByTeamLeader;
import oliveconnectBE.entities.TourByTeamLeaderKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface TourByTeamLeaderRepository extends CassandraRepository<TourByTeamLeader, TourByTeamLeaderKey> {

    @Query("SELECT * FROM tours_by_team_leader WHERE team_leader_id = ?0")
    List<TourByTeamLeader> findByTeamLeaderId(UUID teamLeaderId);
}