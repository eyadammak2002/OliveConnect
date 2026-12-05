package oliveconnectBE.dto;

import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.entities.enums.TourStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Statistiques de l'administrateur ({@code GET /api/admin/stats}). Quantités en tonnes (arrondies à 0,01 t),
 * pourcentages arrondis à 0,1. {@code null} = donnée non renseignée ou non comparable (jamais remplacée par 0).
 * Deux quantités distinctes, jamais additionnées ni substituées l'une à l'autre :
 * <ul>
 *   <li><b>récoltée</b> : enregistrée sur le terrain par le chef d'équipe — saisies par verger, ou à défaut total
 *       déclaré à la clôture d'une collecte sans saisie par verger (règle {@code HarvestQuantities}) ;</li>
 *   <li><b>réceptionnée</b> : poids des réceptions au pressoir non refusées ({@code receipts_by_mill_day.weight_kg}),
 *       enregistré par le responsable du pressoir.</li>
 * </ul>
 * Aucune quantité pressée ni d'huile produite n'est enregistrée : elles ne sont pas exposées.
 */
public final class AdminStatsDtos {

    private AdminStatsDtos() {
    }

    public enum PeriodType { WEEK, MONTH, SEASON, YEAR, LAST_30_DAYS, CUSTOM }

    public record AdminStatsResponse(
            StatsPeriodDTO period,
            StatsFiltersDTO filters,
            KpisDTO kpis,
            List<ActivityPointDTO> activity,
            OrchardsDTO orchards,
            PressoirsDTO pressoirs,
            QualityDTO quality,
            CollectesDTO collectes,
            List<InsightDTO> insights) {
    }

    /**
     * Période analysée et période de comparaison (semaine, mois et personnalisée : période précédente de même
     * durée ; saison et année : un an plus tôt). {@code dataUpdatedAt} : dernière modification connue des
     * collectes ou réceptions de la période (null sans donnée).
     */
    public record StatsPeriodDTO(
            PeriodType type,
            LocalDate from,
            LocalDate to,
            LocalDate previousFrom,
            LocalDate previousTo,
            Granularity granularity,
            Instant generatedAt,
            Instant dataUpdatedAt) {
    }

    public record MillOptionDTO(UUID id, String name, boolean active) {
    }

    /** Filtre pressoir appliqué (null : tous) et pressoirs disponibles pour le filtre. */
    public record StatsFiltersDTO(UUID millId, List<MillOptionDTO> mills) {
    }

    public record KpisDTO(KpiDTO harvested, KpiDTO received, KpiDTO collectes, KpiDTO orchards) {
    }

    /**
     * @param value            valeur de la période (null : non renseignée)
     * @param total            dénominateur des indicateurs « x / y » (collectes, vergers), sinon null
     * @param previous         valeur de la période précédente, null si non renseignée
     * @param variationPercent variation relative en %, null si non comparable
     * @param sparkline        valeurs par intervalle de {@link StatsPeriodDTO#granularity()} (null : intervalle sans donnée)
     * @param coverage         indication de complétude (ex. collectes terminées sans quantité récoltée saisie), sinon null
     */
    public record KpiDTO(Double value, Double total, Double previous, Double variationPercent, List<Double> sparkline,
                         String coverage) {
    }

    /**
     * Un point par intervalle de la granularité. Quantités en tonnes (null : aucune donnée enregistrée dans
     * l'intervalle) ; {@code completedCollectes} : nombre de collectes terminées. « previous* » : intervalle de
     * même rang de la période précédente (null si cette période n'a pas la donnée).
     */
    public record ActivityPointDTO(LocalDate from, LocalDate to, Double harvestedTonnes, double receivedTonnes,
                                   long completedCollectes, Double previousHarvestedTonnes, Double previousReceivedTonnes,
                                   Long previousCompletedCollectes) {
    }

    public enum ActivityStatus { ACTIVE, INACTIVE }

    /**
     * Ligne du classement des vergers (quantité récoltée saisie par verger ; null si aucune saisie). Un verger
     * actif sur la période précédente mais plus sur la période courante apparaît avec le statut INACTIVE.
     */
    public record OrchardRankDTO(UUID orchardId, String name, String farmerName, String region, Double harvestedTonnes,
                                 Double estimatedTonnes, long collectes, long completedCollectes,
                                 Double contributionPercent, Double previousHarvestedTonnes, Double variationPercent,
                                 LocalDate lastCollecteDay, ActivityStatus status) {
    }

    /** {@code totalTonnes} : somme des saisies par verger (null si aucune saisie sur la période). */
    /** {@code totalTonnes} : part attribuable aux vergers (saisies par verger uniquement). */
    public record OrchardsDTO(Double totalTonnes, long totalOrchards, long activeOrchards, long orchardsWithHarvest,
                              List<OrchardRankDTO> ranking) {
    }

    /**
     * Pressoir sur la période. Capacité de la période = capacité journalière × jours ; charge = poids reçu /
     * capacité ; restant = capacité − poids reçu (null sans capacité enregistrée). {@code availableTonnes} :
     * capacité disponible déclarée par le pressoir (valeur actuelle, mise à jour le {@code capacityUpdatedAt}).
     */
    public record PressoirStatsDTO(UUID id, String name, boolean active, long collectes, long receipts,
                                   long refusedReceipts, double receivedTonnes, double refusedTonnes,
                                   double capacityTonnes, Double loadPercent, Double remainingTonnes,
                                   double dailyCapacityTonnes, double availableTonnes, Instant capacityUpdatedAt,
                                   Double averageAcidity) {
    }

    public record PressoirsDTO(List<PressoirStatsDTO> items, double totalCapacityTonnes, double totalReceivedTonnes,
                               Double averageLoadPercent, UUID mostLoadedId, UUID mostAvailableId) {
    }

    /** Catégorie enregistrée : part en poids ({@code percent}) et en nombre de réceptions ({@code lotsPercent}). */
    public record QualityShareDTO(String quality, String label, long lots, double tonnes, double percent,
                                  double lotsPercent, Long previousLots, Double previousPercent, Double previousLotsPercent) {
    }

    /** Part « bonne qualité » = poids EXCELLENT + GOOD / poids des réceptions qualifiées. */
    public record QualityPointDTO(LocalDate from, LocalDate to, double receivedTonnes, long lots,
                                  Double goodSharePercent, Double averageAcidity) {
    }

    /** {@code items} : catégories présentes sur la période ou la période précédente (aucune catégorie vide). */
    public record QualityDTO(long totalLots, long previousTotalLots, double totalTonnes, List<QualityShareDTO> items,
                             String dominant, Double goodSharePercent, Double previousGoodSharePercent,
                             Double averageAcidity, Double previousAverageAcidity, List<QualityPointDTO> trend) {
    }

    public record CollecteBucketDTO(LocalDate from, LocalDate to, long completed, long inProgress, long planned,
                                    long cancelled) {
    }

    /**
     * Collecte (tournée) de la période ; {@code harvestedTonnes} : quantité récoltée (null : non saisie) ;
     * {@code overdue} : date prévue dépassée et ni terminée ni annulée.
     */
    public record CollecteItemDTO(UUID tourId, LocalDate day, TourStatus status, List<String> orchardNames,
                                  String teamLeaderName, String pressoirName, Double harvestedTonnes, boolean overdue) {
    }

    /**
     * Collectes de la période, tous statuts. Taux de réalisation = terminées / collectes non annulées (null si
     * aucune). {@code harvestedTonnes} : quantité récoltée des collectes non annulées ({@code completedWithoutQuantity} :
     * collectes terminées sans quantité récoltée saisie). Durée moyenne mesurée sur {@code measuredDurations} collectes.
     */
    public record CollectesDTO(long completed, long inProgress, long planned, long cancelled, long total, long overdue,
                               Double completionRatePercent, Long previousCompleted, Double previousCompletionRatePercent,
                               Double averageDurationMinutes, long measuredDurations, Double harvestedTonnes,
                               long completedWithoutQuantity, List<CollecteBucketDTO> buckets, List<CollecteItemDTO> items) {
    }

    public enum InsightSeverity { SUCCESS, INFO, WARNING, CRITICAL }

    /** {@code value} : chiffre clé affiché en évidence ; {@code link} : route frontend de la page concernée. */
    public record InsightDTO(String code, InsightSeverity severity, String title, String message, String value,
                             String link) {
    }
}
