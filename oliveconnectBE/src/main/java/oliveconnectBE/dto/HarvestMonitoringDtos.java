package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.TourStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * DTOs du suivi des récoltes (administrateur). Toutes les quantités sont en kilogrammes et
 * proviennent des tournées enregistrées (table tours_all) :
 * <ul>
 *   <li>quantité d'une étape = {@code harvested_quantity} saisie par le chef d'équipe ;</li>
 *   <li>tournée clôturée sans saisie par verger = {@code harvested_quantity_kg} de la tournée,
 *       comptée dans les totaux mais « non ventilée » par verger.</li>
 * </ul>
 */
public final class HarvestMonitoringDtos {

    private HarvestMonitoringDtos() {
    }

    public enum Granularity { DAY, WEEK, MONTH }

    public record HarvestMonitoringResponse(
            LocalDate from,
            LocalDate to,
            Granularity granularity,
            HarvestSummaryDTO summary,
            List<OrchardHarvestProgressDTO> orchards,
            HarvestDistributionDTO distribution,
            List<HarvestPeriodDTO> evolution,
            List<HarvestOperationDTO> recentOperations) {
    }

    /**
     * Indicateurs de la période. Les valeurs « previous* » portent sur la même période un an plus tôt
     * (null quand aucune donnée n'existe à comparer).
     */
    public record HarvestSummaryDTO(
            long inProgressCount,
            long completedCount,
            long plannedCount,
            double totalHarvestedKg,
            double unallocatedKg,
            long orchardsWithActivity,
            long totalOrchards,
            Long previousCompletedCount,
            Double previousHarvestedKg) {
    }

    /** Avancement d'un verger : progression calculée uniquement si une quantité estimée existe. */
    public record OrchardHarvestProgressDTO(
            UUID orchardId,
            String orchardName,
            String farmerName,
            BigDecimal areaHa,
            double harvestedKg,
            Double targetKg,
            Double progressPercent,
            TourStatus status,
            boolean hasUnallocatedTour,
            List<OrchardHarvestStopDTO> stops) {
    }

    /** Passage d'une tournée sur le verger (détail affiché dans la fenêtre « Détails »). */
    public record OrchardHarvestStopDTO(
            UUID tourId,
            UUID requestId,
            Instant scheduledDate,
            TourStatus tourStatus,
            HarvestRequestStatus stopStatus,
            String teamLeaderName,
            Double estimatedKg,
            Double harvestedKg) {
    }

    public record HarvestDistributionDTO(
            double totalKg,
            double unallocatedKg,
            List<HarvestShareDTO> shares) {
    }

    public record HarvestShareDTO(UUID orchardId, String orchardName, double harvestedKg, double percent) {
    }

    /** Agrégat d'une période [start, end[ (dates locales Africa/Tunis). */
    public record HarvestPeriodDTO(
            LocalDate start,
            LocalDate end,
            double harvestedKg,
            long toursCount,
            long orchardsCount) {
    }

    public record HarvestOperationDTO(
            UUID tourId,
            TourStatus status,
            List<String> orchardNames,
            String teamLeaderName,
            Instant scheduledDate,
            Instant occurredAt,
            Double quantityKg,
            boolean allocatedByOrchard) {
    }
}
