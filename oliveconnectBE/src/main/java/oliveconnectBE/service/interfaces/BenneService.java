package oliveconnectBE.service.interfaces;

import java.util.List;
import java.util.UUID;

import oliveconnectBE.dto.BenneRequest;
import oliveconnectBE.dto.BenneResponse;

public interface BenneService {

    BenneResponse create(BenneRequest request);

    List<BenneResponse> findAll(Boolean available);

    BenneResponse findById(UUID id);

    BenneResponse update(UUID id, BenneRequest request);

    void delete(UUID id);

    long countAvailable();
}