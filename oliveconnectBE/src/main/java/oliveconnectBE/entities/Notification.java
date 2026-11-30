package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.NotificationPriority;

import java.time.Instant;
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

    /** Utilisateur qui a réalisé l'action (null pour une tâche système). */
    @Column("sender_id")
    private UUID senderId;

    @Column("sender_name")
    private String senderName;

    /** FORWARD : vers l'acteur suivant ; BACKWARD : retour vers un acteur précédent. */
    private NotificationDirection direction;

    private NotificationPriority priority;

    /** Action métier qui a déclenché la notification (ex. « Refus de la demande »). */
    private String action;

    @Column("previous_status")
    private String previousStatus;

    @Column("new_status")
    private String newStatus;

    /** Motif d'un retour (refus, annulation…), quand l'action en comporte un. */
    private String reason;

    /** Ce que le destinataire doit faire ensuite (adapté à son rôle). */
    @Column("expected_action")
    private String expectedAction;

    @Column("read_at")
    private Instant readAt;

    public UUID getSenderId() { return senderId; }
    public void setSenderId(UUID senderId) { this.senderId = senderId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public NotificationDirection getDirection() { return direction; }
    public void setDirection(NotificationDirection direction) { this.direction = direction; }
    public NotificationPriority getPriority() { return priority; }
    public void setPriority(NotificationPriority priority) { this.priority = priority; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getPreviousStatus() { return previousStatus; }
    public void setPreviousStatus(String previousStatus) { this.previousStatus = previousStatus; }
    public String getNewStatus() { return newStatus; }
    public void setNewStatus(String newStatus) { this.newStatus = newStatus; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getExpectedAction() { return expectedAction; }
    public void setExpectedAction(String expectedAction) { this.expectedAction = expectedAction; }
    public Instant getReadAt() { return readAt; }
    public void setReadAt(Instant readAt) { this.readAt = readAt; }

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