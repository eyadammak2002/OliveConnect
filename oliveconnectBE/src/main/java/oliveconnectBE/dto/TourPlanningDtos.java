package oliveconnectBE.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import oliveconnectBE.entities.enums.HarvestRequestType;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** DTOs de la planification des tournées (calendrier mensuel, contexte d'une date, itinéraire). */
public final class TourPlanningDtos {

    private TourPlanningDtos() {
    }

    /** Résumé d'un jour du calendrier de planification. */
    public record CalendarDaySummaryDTO(
            LocalDate date,
            int toursCount,
            int rainProbability,
            @JsonProperty("isRainWarning") boolean isRainWarning,
            /** {@code false} au-delà de l'horizon de prévision (16 jours) ou si le service météo est indisponible. */
            boolean weatherAvailable,
            String weatherCondition,
            int availableBennesCount,
            int availableTractorsCount,
            int availableTeamLeadersCount,
            @JsonProperty("isPast") boolean isPast,
            @JsonProperty("isBlocked") boolean isBlocked
    ) {}

    /** Tout ce qu'il faut pour planifier une tournée à une date donnée, en un seul appel. */
    public record PlanningContextDTO(
            LocalDate date,
            CalendarDaySummaryDTO summary,
            /** Demandes approuvées (VALIDATED), URGENT en premier. */
            List<PlanningRequestDTO> requests,
            /** Ressources libres à cette date, par catégorie : TEAM_LEADER, BENNE, TRACTOR, WORKER, EQUIPMENT. */
            Map<String, List<AvailableResourceDTO>> resources,
            List<PressoirCapacityDTO> pressoirs,
            DayWeatherDTO weather
    ) {}

    public record PlanningRequestDTO(
            UUID requestId,
            UUID farmerId,
            String farmerName,
            UUID orchardId,
            String orchardName,
            HarvestRequestType requestType,
            LocalDate preferredDate,
            Integer estimatedQuantityKg,
            String urgencyReason,
            Double latitude,
            Double longitude
    ) {}

    /**
     * Ressource disponible. {@code capacityKg} est renseigné pour les bennes,
     * {@code quantity} pour le matériel en stock.
     */
    public record AvailableResourceDTO(
            UUID id,
            String name,
            String category,
            String details,
            Double capacityKg,
            Integer quantity
    ) {}

    public record PressoirCapacityDTO(
            UUID pressoirId,
            String pressoirName,
            double dailyCapacityKg,
            double remainingCapacityKg,
            Double latitude,
            Double longitude
    ) {}

    public record DayWeatherDTO(
            boolean available,
            int rainProbability,
            @JsonProperty("isRainWarning") boolean isRainWarning,
            String weatherCondition,
            Double precipitationMm,
            int threshold
    ) {}

    /** Les étapes sont des demandes de récolte (chacune porte son verger et ses coordonnées GPS). */
    public record OptimizeRouteRequest(
            @NotEmpty List<UUID> requestIds,
            @NotNull UUID pressoirId
    ) {}

    public record OptimizedRouteDTO(
            List<RouteStopDTO> stops,
            UUID pressoirId,
            String pressoirName,
            Double pressoirLatitude,
            Double pressoirLongitude,
            double totalDistanceKm,
            /** Demandes sans coordonnées GPS, placées en fin d'itinéraire. */
            List<UUID> unlocatedRequestIds
    ) {}

    public record RouteStopDTO(
            int stopOrder,
            UUID requestId,
            UUID orchardId,
            String orchardName,
            String farmerName,
            Double latitude,
            Double longitude,
            Integer estimatedQuantityKg,
            /** Distance jusqu'à l'étape suivante (ou jusqu'au pressoir pour la dernière). */
            Double distanceToNextKm
    ) {}
}
