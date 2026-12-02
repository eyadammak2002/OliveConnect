package oliveconnectBE.service.impl;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dto.ActivityLogDtos.ActivityCategoryDTO;
import oliveconnectBE.dto.ActivityLogDtos.ActivityEventDTO;
import oliveconnectBE.dto.ActivityLogDtos.ActivityFiltersDTO;
import oliveconnectBE.dto.ActivityLogDtos.ActivityKpisDTO;
import oliveconnectBE.dto.ActivityLogDtos.ActivityLogResponse;
import oliveconnectBE.dto.ActivityLogDtos.ActivityOptionDTO;
import oliveconnectBE.dto.ActivityLogDtos.ActivityPageDTO;
import oliveconnectBE.dto.ActivityLogDtos.ActivityPeriodDTO;
import oliveconnectBE.dto.ActivityLogDtos.ActivityPointDTO;
import oliveconnectBE.dto.ActivityLogDtos.ActivityUserDTO;
import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.entities.BusinessEventByDay;
import oliveconnectBE.events.BusinessEventStore;
import oliveconnectBE.exception.InvalidStatsQueryException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Journal d'activité de l'administrateur, en lecture seule, sur l'historique des événements métier.
 * <ul>
 *   <li><b>Catégorie</b> : dérivée du type d'événement réellement enregistré (aucune catégorie inventée).</li>
 *   <li><b>Événement important</b> : annulation, refus, suppression, retard, alerte, incident signalé,
 *       indisponibilité d'une ressource, changement de rôle ou de statut d'un pressoir.</li>
 *   <li>Les métadonnées dont la clé évoque un secret (mot de passe, jeton…) ne sont jamais renvoyées.</li>
 * </ul>
 */
@Service
public class ActivityLogService {

    /** Volume maximal lu par période (partitions journalières lues du plus récent au plus ancien). */
    static final int MAX_EVENTS = 20_000;
    static final int MAX_PAGE_SIZE = 5_000;
    static final int MAX_CUSTOM_DAYS = 366;
    static final int TOP_USERS = 5;

    /** Catégories, dans l'ordre d'affichage ; la première dont le prédicat accepte le type d'événement l'emporte. */
    record Category(String key, String label, Predicate<String> matches) {
    }

    static final List<Category> CATEGORIES = List.of(
            new Category("HARVESTS", "Récoltes", t -> t.startsWith("ORCHARD_HARVEST_") || t.equals("TOUR_STOP_HARVESTED")
                    || t.equals("HARVEST_QUANTITY_UPDATED") || t.equals("TOUR_HARVESTED")),
            new Category("REQUESTS", "Demandes de récolte", t -> t.startsWith("HARVEST_REQUEST_")),
            new Category("RECEPTIONS", "Réceptions au pressoir", t -> t.startsWith("RECEIPT_") || t.equals("TOUR_RECEIVED")),
            new Category("COLLECTES", "Collectes", t -> t.startsWith("TOUR_")),
            new Category("PRESSOIRS", "Pressoirs", t -> t.startsWith("MILL_")),
            new Category("ORCHARDS", "Vergers", t -> t.startsWith("ORCHARD_")),
            new Category("INCIDENTS", "Incidents terrain", t -> t.startsWith("INCIDENT_") || t.startsWith("FIELD_INCIDENT")),
            new Category("RESOURCES", "Ressources", t -> t.startsWith("RESOURCE_")),
            new Category("ACCOUNTS", "Comptes et accès", t -> t.startsWith("ACCOUNT_") || t.startsWith("REGISTRATION_")),
            new Category("AUTH", "Connexions", t -> t.startsWith("AUTH_")));
    static final Category OTHER = new Category("OTHER", "Autres", t -> true);

    static final List<String> IMPORTANT_MARKERS = List.of("CANCELLED", "REJECTED", "DELETED", "REFUSED", "DELAYED",
            "ALERT", "INCIDENT_REPORTED", "ROLE_CHANGED", "UNAVAILABLE", "REOPENED", "MILL_STATUS_CHANGED");
    static final List<String> SENSITIVE_KEYS = List.of("password", "token", "secret", "hash", "credential");

    static final Map<String, String> ROLE_LABELS = Map.of(
            "ADMIN", "Administrateur", "FARMER", "Agriculteur", "COLLECTION_MANAGER", "Responsable de collecte",
            "TEAM_LEADER", "Chef d'équipe", "LOGISTICS_MANAGER", "Responsable logistique",
            "MILL_MANAGER", "Responsable du pressoir", "SYSTEM", "Système");

    private final BusinessEventStore store;

    public ActivityLogService(BusinessEventStore store) {
        this.store = store;
    }

    public ActivityLogResponse log(String period, String from, String to, String category, UUID actorId, String role,
                                   Boolean important, String query, int page, int size) {
        return log(period, from, to, category, actorId, role, important, query, page, size, LocalDate.now(ResourceTime.ZONE));
    }

    ActivityLogResponse log(String period, String from, String to, String category, UUID actorId, String role,
                            Boolean important, String query, int page, int size, LocalDate today) {
        Range range = range(period, from, to, today);
        if (page < 0) throw new InvalidStatsQueryException("La page doit être positive.");
        if (size < 1 || size > MAX_PAGE_SIZE) throw new InvalidStatsQueryException("La taille de page doit être comprise entre 1 et " + MAX_PAGE_SIZE + ".");

        List<BusinessEventByDay> rows = store.between(range.from, range.to, MAX_EVENTS);
        List<BusinessEventByDay> previousRows = store.between(range.previousFrom, range.previousTo, MAX_EVENTS);
        boolean truncated = rows.size() >= MAX_EVENTS;
        List<ActivityEventDTO> events = rows.stream().map(ActivityLogService::toDto)
                .sorted(Comparator.comparing(ActivityEventDTO::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        List<ActivityEventDTO> previous = previousRows.stream().map(ActivityLogService::toDto).toList();

        List<BusinessEventByDay> last = store.recent(1);
        BusinessEventByDay latest = last.isEmpty() ? null : last.get(0);
        long importantCount = events.stream().filter(ActivityEventDTO::important).count();
        long previousImportant = previous.stream().filter(ActivityEventDTO::important).count();
        long users = activeUsers(events);
        long previousUsers = activeUsers(previous);
        boolean comparable = previousRows.size() < MAX_EVENTS;
        ActivityKpisDTO kpis = new ActivityKpisDTO(events.size(),
                comparable ? (long) previous.size() : null, comparable ? variation(events.size(), previous.size()) : null,
                users, comparable ? previousUsers : null, comparable ? variation(users, previousUsers) : null,
                importantCount, comparable ? previousImportant : null, comparable ? variation(importantCount, previousImportant) : null,
                latest == null ? null : latest.getKey().getCreatedAt(), latest == null ? null : latest.getTitle(),
                latest == null ? null : actorName(latest.getActorName(), latest.getActorRole()));

        Predicate<ActivityEventDTO> filter = filter(category, actorId, role, important, query);
        List<ActivityEventDTO> filtered = events.stream().filter(filter).toList();
        int fromIndex = (int) Math.min((long) page * size, filtered.size());
        int toIndex = Math.min(fromIndex + size, filtered.size());

        return new ActivityLogResponse(
                new ActivityPeriodDTO(range.key, range.from, range.to, range.previousFrom, range.previousTo, range.granularity,
                        truncated, Instant.now()),
                kpis, timeline(events, range), categories(events), topUsers(events),
                new ActivityPageDTO(filtered.subList(fromIndex, toIndex), filtered.size(), page, size),
                filters(events));
    }

    /* ---------- Période ---------- */

    record Range(String key, LocalDate from, LocalDate to, LocalDate previousFrom, LocalDate previousTo, Granularity granularity) {
    }

    static Range range(String period, String fromParam, String toParam, LocalDate today) {
        String key = period == null || period.isBlank() ? "7d" : period.trim().toLowerCase(Locale.ROOT);
        LocalDate from;
        LocalDate to = today;
        switch (key) {
            case "7d" -> from = today.minusDays(6);
            case "30d" -> from = today.minusDays(29);
            case "90d" -> from = today.minusDays(89);
            case "1y" -> from = today.minusDays(364);
            case "custom" -> {
                if (fromParam == null || toParam == null || fromParam.isBlank() || toParam.isBlank()) {
                    throw new InvalidStatsQueryException("Les paramètres from et to sont obligatoires avec period=custom.");
                }
                try {
                    from = LocalDate.parse(fromParam.trim());
                    to = LocalDate.parse(toParam.trim());
                } catch (DateTimeParseException ex) {
                    throw new InvalidStatsQueryException("Les dates doivent être au format YYYY-MM-DD.");
                }
                if (to.isBefore(from)) throw new InvalidStatsQueryException("La date de fin doit être postérieure ou égale à la date de début.");
                if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_CUSTOM_DAYS) {
                    throw new InvalidStatsQueryException("La période ne peut pas dépasser " + MAX_CUSTOM_DAYS + " jours.");
                }
            }
            default -> throw new InvalidStatsQueryException("Période inconnue : utilisez 7d, 30d, 90d, 1y ou custom.");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        Granularity granularity = days <= 31 ? Granularity.DAY : days <= 120 ? Granularity.WEEK : Granularity.MONTH;
        return new Range(key, from, to, from.minusDays(days), from.minusDays(1), granularity);
    }

    /* ---------- Agrégats ---------- */

    private static List<ActivityPointDTO> timeline(List<ActivityEventDTO> events, Range range) {
        List<LocalDate[]> buckets = HarvestMonitoringServiceImpl.buckets(range.from, range.to, range.granularity);
        Map<LocalDate, long[]> byDay = new HashMap<>();
        for (ActivityEventDTO e : events) {
            long[] acc = byDay.computeIfAbsent(day(e.createdAt()), k -> new long[2]);
            acc[0]++;
            if (e.important()) acc[1]++;
        }
        List<ActivityPointDTO> points = new ArrayList<>();
        for (LocalDate[] b : buckets) {
            long count = 0;
            long important = 0;
            for (LocalDate d = b[0]; d.isBefore(b[1]); d = d.plusDays(1)) {
                long[] acc = byDay.get(d);
                if (acc == null) continue;
                count += acc[0];
                important += acc[1];
            }
            points.add(new ActivityPointDTO(b[0], b[1].minusDays(1), count, important));
        }
        return points;
    }

    private static List<ActivityCategoryDTO> categories(List<ActivityEventDTO> events) {
        Map<String, Long> counts = events.stream().collect(Collectors.groupingBy(ActivityEventDTO::category, Collectors.counting()));
        List<ActivityCategoryDTO> result = new ArrayList<>();
        for (Category c : allCategories()) {
            long count = counts.getOrDefault(c.key(), 0L);
            if (count > 0) result.add(new ActivityCategoryDTO(c.key(), c.label(), count, percent(count, events.size())));
        }
        result.sort(Comparator.comparingLong(ActivityCategoryDTO::count).reversed());
        return result;
    }

    private static List<ActivityUserDTO> topUsers(List<ActivityEventDTO> events) {
        Map<UUID, List<ActivityEventDTO>> byActor = events.stream().filter(e -> e.actorId() != null)
                .collect(Collectors.groupingBy(ActivityEventDTO::actorId));
        long total = byActor.values().stream().mapToLong(List::size).sum();
        return byActor.entrySet().stream()
                .map(entry -> {
                    ActivityEventDTO any = entry.getValue().get(0);
                    return new ActivityUserDTO(entry.getKey(), any.actorName(), any.actorRole(), entry.getValue().size(),
                            percent(entry.getValue().size(), total));
                })
                .sorted(Comparator.comparingLong(ActivityUserDTO::count).reversed()
                        .thenComparing(ActivityUserDTO::name, Comparator.nullsLast(String::compareToIgnoreCase)))
                .limit(TOP_USERS)
                .toList();
    }

    private static ActivityFiltersDTO filters(List<ActivityEventDTO> events) {
        List<ActivityOptionDTO> categories = categories(events).stream()
                .map(c -> new ActivityOptionDTO(c.key(), c.label(), c.count())).toList();
        Map<UUID, List<ActivityEventDTO>> byActor = events.stream().filter(e -> e.actorId() != null)
                .collect(Collectors.groupingBy(ActivityEventDTO::actorId));
        List<ActivityOptionDTO> users = byActor.entrySet().stream()
                .map(e -> new ActivityOptionDTO(e.getKey().toString(), e.getValue().get(0).actorName(), e.getValue().size()))
                .sorted(Comparator.comparing(ActivityOptionDTO::label, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
        Map<String, Long> roles = events.stream().filter(e -> e.actorRole() != null)
                .collect(Collectors.groupingBy(ActivityEventDTO::actorRole, LinkedHashMap::new, Collectors.counting()));
        List<ActivityOptionDTO> roleOptions = roles.entrySet().stream()
                .map(e -> new ActivityOptionDTO(e.getKey(), ROLE_LABELS.getOrDefault(e.getKey(), e.getKey()), e.getValue()))
                .sorted(Comparator.comparing(ActivityOptionDTO::label))
                .toList();
        return new ActivityFiltersDTO(categories, users, roleOptions);
    }

    private static Predicate<ActivityEventDTO> filter(String category, UUID actorId, String role, Boolean important, String query) {
        String q = query == null || query.isBlank() ? null : normalize(query);
        return e -> (category == null || category.isBlank() || category.equals(e.category()))
                && (actorId == null || actorId.equals(e.actorId()))
                && (role == null || role.isBlank() || role.equals(e.actorRole()))
                && (important == null || important == e.important())
                && (q == null || List.of(nz(e.title()), nz(e.description()), nz(e.actorName()), nz(e.categoryLabel()))
                        .stream().anyMatch(text -> normalize(text).contains(q)));
    }

    private static long activeUsers(List<ActivityEventDTO> events) {
        return events.stream().map(ActivityEventDTO::actorId).filter(Objects::nonNull).distinct().count();
    }

    /* ---------- Conversion ---------- */

    static ActivityEventDTO toDto(BusinessEventByDay row) {
        String type = nz(row.getEventType());
        Category category = category(type);
        Map<String, String> metadata = new LinkedHashMap<>();
        if (row.getMetadata() != null) {
            row.getMetadata().forEach((k, v) -> {
                String key = k.toLowerCase(Locale.ROOT);
                if (SENSITIVE_KEYS.stream().noneMatch(key::contains)) metadata.put(k, v);
            });
        }
        return new ActivityEventDTO(row.getKey().getEventId(), row.getKey().getCreatedAt(), category.key(), category.label(),
                type, row.getTitle(), row.getDescription(), row.getActorId(),
                actorName(row.getActorName(), row.getActorRole()), row.getActorRole(), row.getEntityType(),
                row.getEntityId(), row.getReferenceId(), row.getOldStatus(), row.getNewStatus(), isImportant(type), metadata);
    }

    static Category category(String eventType) {
        return CATEGORIES.stream().filter(c -> c.matches().test(eventType)).findFirst().orElse(OTHER);
    }

    static boolean isImportant(String eventType) {
        return IMPORTANT_MARKERS.stream().anyMatch(eventType::contains);
    }

    private static List<Category> allCategories() {
        List<Category> all = new ArrayList<>(CATEGORIES);
        all.add(OTHER);
        return all;
    }

    private static String actorName(String name, String role) {
        if (name != null && !name.isBlank()) return name;
        return "SYSTEM".equals(role) ? "Système" : null;
    }

    private static LocalDate day(Instant instant) {
        return instant.atZone(ResourceTime.ZONE).toLocalDate();
    }

    private static Double variation(long current, long previous) {
        if (previous == 0) return current == 0 ? 0.0 : null;
        return Math.round((current - previous) * 1000.0 / previous) / 10.0;
    }

    private static double percent(long part, long total) {
        return total == 0 ? 0 : Math.round(part * 1000.0 / total) / 10.0;
    }

    private static String normalize(String value) {
        return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }
}
