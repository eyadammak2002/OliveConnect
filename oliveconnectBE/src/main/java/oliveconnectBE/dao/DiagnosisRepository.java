package oliveconnectBE.dao;

import oliveconnectBE.entities.Diagnosis;
import oliveconnectBE.entities.DiagnosisKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;

import java.util.List;
import java.util.UUID;

public interface DiagnosisRepository extends CassandraRepository<Diagnosis, DiagnosisKey> {

    @Query("SELECT * FROM diagnoses WHERE farmer_id = ?0")
    List<Diagnosis> findByFarmerId(UUID farmerId);
}
