
package oliveconnectBE.service.impl;

import oliveconnectBE.dao.TractorRepository;
import oliveconnectBE.dto.TractorRequest;
import oliveconnectBE.dto.TractorResponse;
import oliveconnectBE.entities.Tractor;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.mapper.TractorMapper;
import oliveconnectBE.service.interfaces.TractorService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class TractorServiceImpl implements TractorService {

    private final TractorRepository tractorRepository;
    private final TractorMapper mapper;

    public TractorServiceImpl(
            TractorRepository tractorRepository,
            TractorMapper mapper) {
        this.tractorRepository = tractorRepository;
        this.mapper = mapper;
    }

    @Override
    public TractorResponse create(TractorRequest request) {
        Tractor tractor = mapper.toEntity(request);

        tractor.setId(UUID.randomUUID());
        tractor.setCreatedAt(Instant.now());

        if (request.available() == null) {
            tractor.setAvailable(true);
        }

        return mapper.toResponse(tractorRepository.save(tractor));
    }

    @Override
    public List<TractorResponse> findAll(Boolean available) {
        return tractorRepository.findAll().stream()
                .filter(t -> available == null || t.isAvailable() == available)
                .sorted(Comparator.comparing(
                        Tractor::getReference,
                        String.CASE_INSENSITIVE_ORDER))
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public TractorResponse findById(UUID id) {
        return mapper.toResponse(getOrThrow(id));
    }

    @Override
    public TractorResponse update(UUID id, TractorRequest request) {
        Tractor tractor = getOrThrow(id);

        mapper.apply(request, tractor);

        return mapper.toResponse(tractorRepository.save(tractor));
    }

    @Override
    public void delete(UUID id) {
        tractorRepository.delete(getOrThrow(id));
    }

    @Override
    public long countAvailable() {
        return tractorRepository.findAll().stream()
                .filter(Tractor::isAvailable)
                .count();
    }

    private Tractor getOrThrow(UUID id) {
        return tractorRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Tracteur introuvable : " + id));
    }
}
