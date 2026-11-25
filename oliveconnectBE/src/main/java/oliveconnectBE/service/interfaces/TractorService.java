
package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.TractorRequest;
import oliveconnectBE.dto.TractorResponse;

import java.util.List;
import java.util.UUID;

public interface TractorService {

    TractorResponse create(TractorRequest request);

    List<TractorResponse> findAll(Boolean available);

    TractorResponse findById(UUID id);

    TractorResponse update(UUID id, TractorRequest request);

    void delete(UUID id);

    long countAvailable();
}
