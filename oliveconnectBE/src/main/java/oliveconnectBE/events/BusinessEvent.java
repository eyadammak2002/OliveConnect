package oliveconnectBE.events;

import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.NotificationPriority;
import oliveconnectBE.entities.enums.Role;

import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Événement métier détecté par comparaison de l'ancien et du nouvel état d'un objet.
 * Il est historisé (tables business_events_*) et, s'il a des destinataires, transformé en notifications.
 */
public class BusinessEvent {

    private final UUID eventId = UUID.randomUUID();
    private final BusinessEntityType entityType;
    private final UUID entityId;
    private final String eventType;
    private final Instant createdAt = Instant.now();
    private String oldStatus;
    private String newStatus;
    private UUID actorId;
    private String actorRole;
    private String actorName;
    private String title;
    private String description;
    private UUID referenceId;
    /** Événement dérivé d'une action sur cette tournée : pas de notification si la tournée a son propre événement. */
    private UUID derivedFromTourId;
    private boolean silenced;
    /** Motif d'un retour (refus, annulation…), repris dans la notification. */
    private String reason;
    /** Surcharges ponctuelles du catalogue (ex. demande urgente, pressoir mis hors service). */
    private NotificationPriority priority;
    private NotificationDirection direction;
    private final Map<String, String> metadata = new LinkedHashMap<>();
    private final Set<UUID> relatedIds = new LinkedHashSet<>();
    private final Set<Role> notifyRoles = EnumSet.noneOf(Role.class);
    private final Set<UUID> notifyUsers = new LinkedHashSet<>();

    public BusinessEvent(BusinessEntityType entityType, UUID entityId, String eventType) {
        this.entityType = entityType;
        this.entityId = entityId;
        this.eventType = eventType;
        this.referenceId = entityId;
    }

    public static BusinessEvent of(BusinessEntityType entityType, UUID entityId, String eventType) {
        return new BusinessEvent(entityType, entityId, eventType);
    }

    public BusinessEvent transition(Object oldStatus, Object newStatus) {
        this.oldStatus = oldStatus == null ? null : oldStatus.toString();
        this.newStatus = newStatus == null ? null : newStatus.toString();
        return this;
    }

    public BusinessEvent text(String title, String description) {
        this.title = title;
        this.description = description;
        return this;
    }

    public BusinessEvent reference(UUID referenceId) {
        if (referenceId != null) this.referenceId = referenceId;
        return this;
    }

    public BusinessEvent meta(String key, Object value) {
        if (value != null) metadata.put(key, value.toString());
        return this;
    }

    public BusinessEvent related(UUID... ids) {
        for (UUID id : ids) {
            if (id != null && !id.equals(entityId)) relatedIds.add(id);
        }
        return this;
    }

    public BusinessEvent related(Iterable<UUID> ids) {
        for (UUID id : ids) related(id);
        return this;
    }

    public BusinessEvent notifyRoles(Role... roles) {
        notifyRoles.addAll(Set.of(roles));
        return this;
    }

    public BusinessEvent notifyUsers(UUID... users) {
        for (UUID user : users) {
            if (user != null) notifyUsers.add(user);
        }
        return this;
    }

    public BusinessEvent derivedFromTour(UUID tourId) {
        this.derivedFromTourId = tourId;
        return this;
    }

    public BusinessEvent reason(String value) {
        this.reason = value == null || value.isBlank() ? null : value.trim();
        return this;
    }

    public BusinessEvent priority(NotificationPriority value) {
        this.priority = value;
        return this;
    }

    public BusinessEvent direction(NotificationDirection value) {
        this.direction = value;
        return this;
    }

    /** Contexte de la notification : auteur, transition de statut, motif et surcharges du catalogue. */
    public NotificationDetails notificationDetails() {
        return new NotificationDetails(actorId, actorName, oldStatus, newStatus, reason, direction, priority, null);
    }

    public void silence() { this.silenced = true; }

    void actor(UUID id, String role, String name) {
        this.actorId = id;
        this.actorRole = role;
        this.actorName = name;
    }

    /** Clé de déduplication : un même événement sur un même objet n'est émis qu'une fois par action. */
    String dedupeKey() {
        return eventType + '|' + entityId + '|' + metadata.getOrDefault("tourId", "");
    }

    public UUID getEventId() { return eventId; }
    public BusinessEntityType getEntityType() { return entityType; }
    public UUID getEntityId() { return entityId; }
    public String getEventType() { return eventType; }
    public Instant getCreatedAt() { return createdAt; }
    public String getOldStatus() { return oldStatus; }
    public String getNewStatus() { return newStatus; }
    public UUID getActorId() { return actorId; }
    public String getActorRole() { return actorRole; }
    public String getActorName() { return actorName; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public UUID getReferenceId() { return referenceId; }
    public UUID getDerivedFromTourId() { return derivedFromTourId; }
    public boolean isSilenced() { return silenced; }
    public String getReason() { return reason; }
    public NotificationPriority getPriority() { return priority; }
    public NotificationDirection getDirection() { return direction; }
    public Map<String, String> getMetadata() { return metadata; }
    public Set<UUID> getRelatedIds() { return relatedIds; }
    public Set<Role> getNotifyRoles() { return notifyRoles; }
    public Set<UUID> getNotifyUsers() { return notifyUsers; }
}
