package oliveconnectBE.dto;

import jakarta.validation.constraints.Size;
import oliveconnectBE.entities.Incident;
import oliveconnectBE.entities.enums.IncidentPriority;
import oliveconnectBE.entities.enums.IncidentStatus;

import java.time.Instant;
import java.util.UUID;

/** Contrats de l'API incidents terrain. */
public final class IncidentDtos {

    private IncidentDtos() { }

    public record IncidentResponse(UUID id, Instant createdAt, Instant updatedAt, UUID tourId, Instant tourDate,
                                   UUID requestId, String orchardName, UUID reportedBy, String reportedByName,
                                   String type, IncidentPriority priority, IncidentStatus status, String description,
                                   UUID assigneeId, String assigneeName, String resolutionNote) {

        public static IncidentResponse of(Incident i) {
            return new IncidentResponse(i.id(), i.getKey().getCreatedAt(), i.getUpdatedAt(), i.getTourId(),
                    i.getTourDate(), i.getRequestId(), i.getOrchardName(), i.getReportedBy(), i.getReportedByName(),
                    i.getType(), i.getPriority(), i.getStatus(), i.getDescription(), i.getAssigneeId(),
                    i.getAssigneeName(), i.getResolutionNote());
        }
    }

    /** Modification par le responsable de collecte : chaque champ est facultatif (null = inchangé). */
    public record IncidentUpdateRequest(IncidentStatus status, IncidentPriority priority, UUID assigneeId,
                                        @Size(max = 1000) String resolutionNote) { }

    public record AssigneeResponse(UUID id, String fullName, String role) { }

    /** Signalement d'un incident sur une livraison (tournée) par le responsable du pressoir. */
    public record IncidentReportRequest(
            @jakarta.validation.constraints.NotNull UUID tourId,
            @jakarta.validation.constraints.NotBlank @Size(max = 80) String type,
            @jakarta.validation.constraints.NotBlank
            @jakarta.validation.constraints.Pattern(regexp = "LOW|MEDIUM|HIGH") String priority,
            @jakarta.validation.constraints.NotBlank @Size(min = 10, max = 1000) String description) { }
}
