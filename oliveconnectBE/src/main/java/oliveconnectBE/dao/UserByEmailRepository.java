package oliveconnectBE.dao;

import oliveconnectBE.entities.UserByEmail;
import org.springframework.data.cassandra.repository.CassandraRepository;

public interface UserByEmailRepository extends CassandraRepository<UserByEmail, String> { }