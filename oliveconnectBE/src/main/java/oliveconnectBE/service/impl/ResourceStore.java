package oliveconnectBE.service.impl;

import oliveconnectBE.dao.ResourceRepository;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.ResourceKey;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.exception.ResourceNotFoundException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Accès commun à la table polymorphe {@code resources}, toujours par partition (catégorie). */
@Component
public class ResourceStore {

    private final ResourceRepository repository;

    public ResourceStore(ResourceRepository repository) {
        this.repository = repository;
    }

    public List<Resource> findAll(ResourceCategory category, Boolean available) {
        if (available == null) {
            return repository.findByCategory(category.name());
        }
        if (available) {
            return repository.findByCategoryAndStatus(category.name(), Resource.STATUS_AVAILABLE);
        }
        return repository.findByCategory(category.name()).stream()
                .filter(resource -> !resource.available())
                .toList();
    }

    public Resource getOrThrow(ResourceCategory category, UUID id, String notFoundMessage) {
        return repository.findById(new ResourceKey(category, id))
                .orElseThrow(() -> new ResourceNotFoundException(notFoundMessage + id));
    }

    public Resource create(Resource resource) {
        resource.setCreatedAt(Instant.now());
        return repository.save(resource);
    }

    public Resource save(Resource resource) {
        return repository.save(resource);
    }

    public void delete(Resource resource) {
        repository.delete(resource);
    }

    public long countAvailable(ResourceCategory category) {
        return repository.findByCategoryAndStatus(category.name(), Resource.STATUS_AVAILABLE).size();
    }
}
