package oliveconnectBE.dto;

import oliveconnectBE.entities.BusinessEventRecord;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class BusinessEventDtos {

    private BusinessEventDtos() { }

    public record BusinessEventResponse(UUID eventId, Instant createdAt, String entityType, UUID entityId,
                                        String eventType, String oldStatus, String newStatus, UUID actorId,
                                        String actorRole, String actorName, String title, String description,
                                        UUID referenceId, Map<String, String> metadata) {

        public static BusinessEventResponse of(UUID eventId, Instant createdAt, BusinessEventRecord r) {
            return new BusinessEventResponse(eventId, createdAt, r.getEntityType(), r.getEntityId(), r.getEventType(),
                    r.getOldStatus(), r.getNewStatus(), r.getActorId(), r.getActorRole(), r.getActorName(),
                    r.getTitle(), r.getDescription(), r.getReferenceId(), r.getMetadata());
        }
    }

    /** Indicateurs du tableau de bord du responsable de collecte. */
    public record CollectionSummary(long newRequests, long urgentRequests, long modifiedRequests7d,
                                    long cancelledRequests7d, long toursPlanned, long toursInProgress,
                                    long toursCompleted, double harvestedKg, long orchardsCompleted,
                                    long orchardsInProgressTours, long openIncidents, long deliveriesPending,
                                    long deliveriesReceived, Instant generatedAt) { }
}
