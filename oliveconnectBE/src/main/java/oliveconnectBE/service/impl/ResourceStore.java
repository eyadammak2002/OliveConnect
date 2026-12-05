package oliveconnectBE.service.impl;

import oliveconnectBE.events.BusinessEventTracker;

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
    private final BusinessEventTracker tracker;

    public ResourceStore(ResourceRepository repository, BusinessEventTracker tracker) {
        this.repository = repository;
        this.tracker = tracker;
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
        Resource saved = repository.save(resource);
        tracker.resourceSaved(null, saved);
        return saved;
    }

    /** Toute modification de ressource passe ici : l'état précédent est relu pour détecter les changements. */
    public Resource save(Resource resource) {
        Resource before = tracker.isTracking() && resource.getKey() != null
                ? repository.findById(resource.getKey()).map(ResourceStore::copy).orElse(null) : null;
        Resource saved = repository.save(resource);
        tracker.resourceSaved(before, saved);
        return saved;
    }

    public void delete(Resource resource) {
        repository.delete(resource);
        tracker.resourceSaved(resource, null);
    }

    private static Resource copy(Resource source) {
        Resource copy = new Resource(source.category(), source.resourceId());
        copy.setNameOrMatricule(source.getNameOrMatricule());
        copy.setStatus(source.getStatus());
        copy.setAttributes(source.getAttributes() == null ? new java.util.HashMap<>() : new java.util.HashMap<>(source.getAttributes()));
        copy.setCreatedAt(source.getCreatedAt());
        return copy;
    }

    public long countAvailable(ResourceCategory category) {
        return repository.findByCategoryAndStatus(category.name(), Resource.STATUS_AVAILABLE).size();
    }
}
