package oliveconnectBE.dto;

import java.util.List;

/**
 * Calendrier de planification des tournées.
 * Statut d'un jour : PAST (passé), RESERVED (une tournée existe déjà, non sélectionnable),
 * RAIN_RISK (libre mais pluie probable au-delà du seuil), AVAILABLE (libre).
 */
public record TourCalendarResponse(
        String from,
        String to,
        int rainRiskThreshold,
        boolean weatherAvailable,
        String weatherMessage,
        List<Day> days
) {

    public record Day(
            String date,
            String status,
            Integer precipitationProbability,
            Double precipitation,
            String condition,
            List<String> rainyOrchards,
            List<String> reservedBy
    ) {}
}
