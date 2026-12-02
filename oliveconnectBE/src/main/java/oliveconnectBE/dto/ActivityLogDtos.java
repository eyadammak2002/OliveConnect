package oliveconnectBE.dto;

import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Journal d'activité de l'administrateur ({@code GET /api/admin/activity-log}), construit sur l'historique des
 * événements métier (tables business_events_*). Lecture seule. Les indicateurs, l'évolution, la répartition et le
 * classement portent sur la période ; les filtres (catégorie, utilisateur, rôle, importance, recherche) s'appliquent
 * à la liste.
 */
public final class ActivityLogDtos {

    private ActivityLogDtos() {
    }

    public record ActivityLogResponse(ActivityPeriodDTO period, ActivityKpisDTO kpis, List<ActivityPointDTO> timeline,
                                      List<ActivityCategoryDTO> categories, List<ActivityUserDTO> topUsers,
                                      ActivityPageDTO events, ActivityFiltersDTO filters) {
    }

    /** {@code truncated} : la période dépasse le volume maximal lu ; les chiffres portent sur les plus récents. */
    public record ActivityPeriodDTO(String key, LocalDate from, LocalDate to, LocalDate previousFrom, LocalDate previousTo,
                                    Granularity granularity, boolean truncated, Instant generatedAt) {
    }

    /**
     * {@code previous*} : même indicateur sur la période précédente de même durée (null si non calculable).
     * {@code lastActivityAt} : dernier événement enregistré, toutes périodes confondues (null si aucun).
     */
    public record ActivityKpisDTO(long total, Long previousTotal, Double totalVariation, long activeUsers,
                                  Long previousActiveUsers, Double activeUsersVariation, long important,
                                  Long previousImportant, Double importantVariation, Instant lastActivityAt,
                                  String lastActivityTitle, String lastActivityActor) {
    }

    public record ActivityPointDTO(LocalDate from, LocalDate to, long count, long important) {
    }

    public record ActivityCategoryDTO(String key, String label, long count, double percent) {
    }

    /** Volume d'activité d'un compte sur la période (indicateur de volume, pas de performance). */
    public record ActivityUserDTO(UUID actorId, String name, String role, long count, double sharePercent) {
    }

    public record ActivityEventDTO(UUID eventId, Instant createdAt, String category, String categoryLabel,
                                   String eventType, String title, String description, UUID actorId, String actorName,
                                   String actorRole, String entityType, UUID entityId, UUID referenceId,
                                   String oldStatus, String newStatus, boolean important, Map<String, String> metadata) {
    }

    public record ActivityPageDTO(List<ActivityEventDTO> items, long total, int page, int size) {
    }

    public record ActivityOptionDTO(String value, String label, long count) {
    }

    public record ActivityFiltersDTO(List<ActivityOptionDTO> categories, List<ActivityOptionDTO> users,
                                     List<ActivityOptionDTO> roles) {
    }
}
