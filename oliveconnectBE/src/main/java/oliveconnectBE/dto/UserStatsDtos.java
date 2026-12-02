package oliveconnectBE.dto;

import oliveconnectBE.dto.AdminStatsDtos.ActivityPointDTO;
import oliveconnectBE.dto.AdminStatsDtos.CollectesDTO;
import oliveconnectBE.dto.AdminStatsDtos.InsightDTO;
import oliveconnectBE.dto.AdminStatsDtos.OrchardsDTO;
import oliveconnectBE.dto.AdminStatsDtos.PressoirsDTO;
import oliveconnectBE.dto.AdminStatsDtos.QualityDTO;
import oliveconnectBE.dto.AdminStatsDtos.StatsFiltersDTO;
import oliveconnectBE.dto.AdminStatsDtos.StatsPeriodDTO;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.ReceiptStatus;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Statistiques du compte connecté ({@code GET /api/stats/me}), limitées au périmètre de son rôle. Mêmes
 * conventions que {@link AdminStatsDtos} : tonnes arrondies à 0,01 t, pourcentages à 0,1, {@code null} = donnée
 * non renseignée ou non comparable. Une section absente du périmètre du rôle vaut {@code null} et n'apparaît pas
 * dans {@link ScopeDTO#sections()}.
 */
public final class UserStatsDtos {

    private UserStatsDtos() {
    }

    public record UserStatsResponse(
            ScopeDTO scope,
            StatsPeriodDTO period,
            /* Filtre pressoir : uniquement pour les rôles autorisés à consulter les pressoirs, sinon null. */
            StatsFiltersDTO filters,
            List<KpiCardDTO> kpis,
            /* Séries du graphique d'évolution pertinentes pour le rôle (harvested, collected, received, completed). */
            List<String> activitySeries,
            List<ActivityPointDTO> activity,
            OrchardsDTO orchards,
            CollectesDTO collectes,
            QualityDTO quality,
            PressoirsDTO pressoirs,
            RequestsDTO requests,
            ResourcesDTO resources,
            ReceiptsDTO receipts,
            List<InsightDTO> insights) {
    }

    /**
     * Profil statistique : rôle, périmètre lisible et sections affichées. {@code links} : routes frontend
     * accessibles au rôle, par section (collectes, pressoirs, requests, resources, orchards, harvests, receipts).
     */
    public record ScopeDTO(Role role, String roleLabel, String subtitle, String perimeter, List<String> sections,
                           Map<String, String> links) {
    }

    public enum KpiUnit { TONNES, COUNT, PERCENT }

    /**
     * Indicateur affiché en carte. Pour l'unité PERCENT, {@code variation} est un écart en points ; sinon une
     * variation relative en %. {@code higherIsBetter} : sens favorable d'une hausse (null : neutre).
     * {@code snapshot} : état actuel (ressources), sans période de comparaison.
     */
    public record KpiCardDTO(String key, String label, String hint, KpiUnit unit, Double value, Double total,
                             Double previous, Double variation, List<Double> sparkline, String coverage, String sub,
                             Boolean higherIsBetter, boolean snapshot) {
    }

    /* ---------- Demandes de récolte ---------- */

    public record RequestStatusCountDTO(HarvestRequestStatus status, String label, long count, Long previousCount) {
    }

    /** Demandes déposées par intervalle de la granularité, par type. */
    public record RequestBucketDTO(LocalDate from, LocalDate to, long planned, long urgent) {
    }

    /** {@code farmerName} : renseigné uniquement pour le responsable de collecte. */
    public record RequestItemDTO(UUID id, LocalDate submittedOn, String orchardName, String farmerName,
                                 HarvestRequestType type, HarvestRequestStatus status, LocalDate preferredDate,
                                 Double estimatedTonnes, LocalDate scheduledDay) {
    }

    /**
     * Demandes déposées sur la période (date de dépôt). Taux de planification = (planifiées + terminées) /
     * demandes non annulées (null si aucune).
     */
    public record RequestsDTO(long total, Long previousTotal, Double variationPercent, long pending, long urgent,
                              Double estimatedTonnes, Double scheduledRatePercent, List<RequestStatusCountDTO> byStatus,
                              List<RequestBucketDTO> buckets, List<RequestItemDTO> items) {
    }

    /* ---------- Ressources logistiques ---------- */

    /**
     * État actuel d'une catégorie (statuts enregistrés) et mobilisation sur la période : {@code usedInPeriod}
     * ressources distinctes affectées à au moins une collecte non annulée, {@code assignments} affectations.
     */
    public record ResourceCategoryStatsDTO(ResourceCategory category, String label, long total, long available,
                                           long inTour, long maintenance, long unavailable, long usedInPeriod,
                                           long assignments, Double utilisationPercent) {
    }

    public record ResourceUsageDTO(UUID id, String name, ResourceCategory category, String status, long collectes,
                                   long completedCollectes, long previousCollectes, LocalDate lastUsedDay) {
    }

    /** {@code lowStock} : matériel dont la quantité est inférieure ou égale au seuil d'alerte. */
    public record ResourcesDTO(long total, long available, long inTour, long maintenance, long unavailable,
                               long lowStock, long usedInPeriod, Long previousUsedInPeriod,
                               List<ResourceCategoryStatsDTO> categories, List<ResourceUsageDTO> usage) {
    }

    /* ---------- Réceptions au pressoir ---------- */

    public record ReceiptItemDTO(UUID id, Instant receivedAt, UUID millId, String pressoirName, String benneReference,
                                 double weightTonnes, ReceiptQuality quality, Double acidityPercent,
                                 ReceiptStatus status) {
    }

    public record ReceiptsDTO(long total, long refused, double refusedTonnes, List<ReceiptItemDTO> items) {
    }
}
