package oliveconnectBE.service.impl;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import oliveconnectBE.dao.BenneRepository;
import oliveconnectBE.dto.BenneRequest;
import oliveconnectBE.dto.BenneResponse;
import oliveconnectBE.entities.Benne;
import oliveconnectBE.mapper.BenneMapper;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.BenneService;

@Service
public class BenneServiceImpl implements BenneService {

    private final BenneRepository benneRepository;
    private final BenneMapper benneMapper;

    public BenneServiceImpl(
        BenneRepository benneRepository,
        BenneMapper benneMapper
    ) {
        this.benneRepository = benneRepository;
        this.benneMapper = benneMapper;
    }

    @Override
    public BenneResponse create(BenneRequest request) {
        Benne benne = benneMapper.toEntity(request);

        benne.setId(UUID.randomUUID());
        benne.setCreatedAt(Instant.now());

        if (benne.getAvailable() == null) {
            benne.setAvailable(true);
        }

        Benne saved = benneRepository.save(benne);

        return benneMapper.toResponse(saved);
    }

    @Override
    public List<BenneResponse> findAll(Boolean available) {
        return benneRepository.findAll()
            .stream()
            .filter(benne ->
                available == null
                || available.equals(benne.getAvailable())
            )
            .sorted((b1, b2) ->
                b1.getReference().compareToIgnoreCase(b2.getReference())
            )
            .map(benneMapper::toResponse)
            .toList();
    }

    @Override
    public BenneResponse findById(UUID id) {
        Benne benne = benneRepository.findById(id)
            .orElseThrow(() ->
                new ResourceNotFoundException("Benne introuvable : " + id)
            );

        return benneMapper.toResponse(benne);
    }

    @Override
    public BenneResponse update(UUID id, BenneRequest request) {
        Benne benne = benneRepository.findById(id)
            .orElseThrow(() ->
                new ResourceNotFoundException("Benne introuvable : " + id)
            );

        benneMapper.apply(benne, request);

        Benne updated = benneRepository.save(benne);

        return benneMapper.toResponse(updated);
    }

    @Override
    public void delete(UUID id) {
        if (!benneRepository.existsById(id)) {
            throw new ResourceNotFoundException(
                "Benne introuvable : " + id
            );
        }

        benneRepository.deleteById(id);
    }

    @Override
    public long countAvailable() {
        return benneRepository.findAll()
            .stream()
            .filter(benne -> Boolean.TRUE.equals(benne.getAvailable()))
            .count();
    }
}