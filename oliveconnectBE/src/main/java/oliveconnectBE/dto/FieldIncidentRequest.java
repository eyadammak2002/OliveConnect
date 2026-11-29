package oliveconnectBE.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Incident signalé par le chef d'équipe pendant une tournée (pluie, panne, manque de main-d'œuvre…).
 * Il est transmis aux responsables de collecte sous forme de notification.
 *
 * @param requestId demande (verger) concernée, facultative
 */
public record FieldIncidentRequest(
        @NotBlank @Size(max = 80) String type,
        UUID requestId,
        @NotBlank @Pattern(regexp = "LOW|MEDIUM|HIGH") String priority,
        @NotBlank @Size(min = 10, max = 1000) String description) { }
