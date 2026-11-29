package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.util.UUID;

@Table("notifications")
public class Notification {

    @PrimaryKey
    private NotificationKey key;

    private String title;
    private String message;
    private String type;

    @Column("reference_id")
    private UUID referenceId;

    @Column("is_read")
    private boolean isRead;

    /** Page à ouvrir au clic, calculée pour le rôle du destinataire (ex. /pressoirs?tour=…). */
    @Column("target_route")
    private String targetRoute;

    @Column("entity_type")
    private String entityType;

    @Column("entity_id")
    private UUID entityId;

    public String getTargetRoute() { return targetRoute; }
    public void setTargetRoute(String targetRoute) { this.targetRoute = targetRoute; }
    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }
    public UUID getEntityId() { return entityId; }
    public void setEntityId(UUID entityId) { this.entityId = entityId; }

    public NotificationKey getKey() { return key; }
    public void setKey(NotificationKey key) { this.key = key; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public UUID getReferenceId() { return referenceId; }
    public void setReferenceId(UUID referenceId) { this.referenceId = referenceId; }
    public boolean isRead() { return isRead; }
    public void setRead(boolean read) { isRead = read; }
}