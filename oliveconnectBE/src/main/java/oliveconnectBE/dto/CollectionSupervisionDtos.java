package oliveconnectBE.dto;

import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.entities.enums.TourStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * DTOs de la supervision des collectes (administrateur). Une collecte est une tournée (table tours_all) ;
 * chaque étape de la tournée est un lieu de collecte (verger). Quantités en kilogrammes, selon la même
 * règle que le suivi des récoltes : saisies par verger du chef d'équipe, sinon total déclaré à la clôture.
 */
public final class CollectionSupervisionDtos {

    private CollectionSupervisionDtos() {
    }

    /**
     * @param from      premier jour de la période analysée (inclus)
     * @param to        dernier jour de la période analysée (aujourd'hui, inclus)
     * @param upcomingTo dernier jour des collectes planifiées à venir prises en compte (inclus)
     */
    public record CollectionSupervisionResponse(
            LocalDate from,
            LocalDate to,
            LocalDate upcomingTo,
            Granularity granularity,
            CollectionKpiDTO summary,
            List<CollectionPointDTO> points,
            CollectionDistributionDTO distribution,
            List<CollectionPeriodDTO> evolution,
            List<CollectionOperationDTO> recentOperations) {
    }

    /**
     * Indicateurs. Les valeurs « previous* » portent sur la période de même durée qui précède
     * (null quand aucune donnée n'existe à comparer). La durée moyenne est mesurée entre le démarrage
     * et la clôture enregistrés des tournées terminées (null si aucune mesure disponible).
     */
    public record CollectionKpiDTO(
            long inProgressCount,
            long completedCount,
            long plannedCount,
            double collectedKg,
            Double averageDurationMinutes,
            long measuredDurations,
            Long previousCompletedCount,
            Double previousCollectedKg) {
    }

    /** Lieu de collecte : une étape de tournée, positionnée sur la carte. */
    public record CollectionPointDTO(
            UUID tourId,
            UUID requestId,
            UUID orchardId,
            String orchardName,
            String farmerName,
            String region,
            Double latitude,
            Double longitude,
            TourStatus status,
            Instant scheduledDate,
            String teamLeaderName,
            String pressoirName,
            Double estimatedKg,
            Double collectedKg,
            List<VehicleDTO> vehicles) {
    }

    /** Véhicule (tracteur ou benne) affecté à la tournée ; aucune position GPS n'est enregistrée. */
    public record VehicleDTO(String category, String name) {
    }

    /**
     * Répartitions : par verger et par région en kg (période analysée), par statut en nombre de collectes.
     * {@code unallocatedKg} : tournées clôturées sans saisie par verger (comptées dans le total uniquement).
     */
    public record CollectionDistributionDTO(
            double totalKg,
            double unallocatedKg,
            List<CollectionShareDTO> byOrchard,
            List<CollectionShareDTO> byRegion,
            List<CollectionShareDTO> byStatus) {
    }

    /** Part d'une répartition ; {@code label} null quand la donnée n'est pas renseignée. */
    public record CollectionShareDTO(String key, String label, double value, double percent) {
    }

    /** Agrégat d'une période [start, end[ (dates locales Africa/Tunis). */
    public record CollectionPeriodDTO(LocalDate start, LocalDate end, double collectedKg, long completedCount) {
    }

    public record CollectionOperationDTO(
            UUID tourId,
            TourStatus status,
            List<String> orchardNames,
            String teamLeaderName,
            String pressoirName,
            Instant scheduledDate,
            Instant occurredAt,
            Double quantityKg) {
    }
}
