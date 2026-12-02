package oliveconnectBE.events;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.BusinessEventByDayRepository;
import oliveconnectBE.dao.BusinessEventByEntityRepository;
import oliveconnectBE.entities.BusinessEventByDay;
import oliveconnectBE.entities.BusinessEventByEntity;
import oliveconnectBE.entities.BusinessEventRecord;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Écriture et lecture de l'historique métier (indépendant des notifications). */
@Component
public class BusinessEventStore {

    /** Nombre de jours remontés au maximum pour composer le fil d'activité. */
    static final int LOOKBACK_DAYS = 60;

    private final BusinessEventByDayRepository byDay;
    private final BusinessEventByEntityRepository byEntity;

    public BusinessEventStore(BusinessEventByDayRepository byDay, BusinessEventByEntityRepository byEntity) {
        this.byDay = byDay;
        this.byEntity = byEntity;
    }

    public void save(BusinessEvent event) {
        BusinessEventByDay day = fill(new BusinessEventByDay(), event);
        day.setKey(new BusinessEventByDay.Key(LocalDate.ofInstant(event.getCreatedAt(), ResourceTime.ZONE),
                event.getCreatedAt(), event.getEventId()));
        byDay.save(day);

        Set<UUID> timelines = new LinkedHashSet<>();
        if (event.getEntityId() != null) timelines.add(event.getEntityId());
        timelines.addAll(event.getRelatedIds());
        for (UUID timelineId : timelines) {
            BusinessEventByEntity row = fill(new BusinessEventByEntity(), event);
            row.setKey(new BusinessEventByEntity.Key(timelineId, event.getCreatedAt(), event.getEventId()));
            byEntity.save(row);
        }
    }

    /** Événements les plus récents, tous objets confondus. */
    public List<BusinessEventByDay> recent(int limit) {
        List<BusinessEventByDay> result = new ArrayList<>();
        LocalDate day = LocalDate.now(ResourceTime.ZONE);
        for (int i = 0; i < LOOKBACK_DAYS && result.size() < limit; i++, day = day.minusDays(1)) {
            result.addAll(byDay.findByDay(day, limit - result.size()));
        }
        return result;
    }

    /** Événements depuis {@code since} (au plus {@code max}). */
    public List<BusinessEventByDay> since(Instant since, int max) {
        List<BusinessEventByDay> result = new ArrayList<>();
        LocalDate first = LocalDate.ofInstant(since, ResourceTime.ZONE);
        for (LocalDate day = LocalDate.now(ResourceTime.ZONE); !day.isBefore(first) && result.size() < max;
             day = day.minusDays(1)) {
            byDay.findByDay(day, max - result.size()).stream()
                    .filter(e -> !e.getKey().getCreatedAt().isBefore(since))
                    .forEach(result::add);
        }
        return result;
    }

    /**
     * Événements de [{@code first}, {@code last}] (jours inclus), du plus récent au plus ancien, au plus {@code max} :
     * une lecture par partition journalière.
     */
    public List<BusinessEventByDay> between(LocalDate first, LocalDate last, int max) {
        List<BusinessEventByDay> result = new ArrayList<>();
        for (LocalDate day = last; !day.isBefore(first) && result.size() < max; day = day.minusDays(1)) {
            result.addAll(byDay.findByDay(day, max - result.size()));
        }
        return result;
    }

    /** Chronologie d'un objet (et des événements des objets qui lui sont liés). */
    public List<BusinessEventByEntity> timeline(UUID entityId, int limit) {
        return byEntity.findTimeline(entityId, limit);
    }

    public boolean hasEvent(UUID entityId, String eventType) {
        return byEntity.findTimeline(entityId, 200).stream().anyMatch(e -> eventType.equals(e.getEventType()));
    }

    private static <T extends BusinessEventRecord> T fill(T row, BusinessEvent event) {
        row.setEntityType(event.getEntityType().name());
        row.setEntityId(event.getEntityId());
        row.setEventType(event.getEventType());
        row.setOldStatus(event.getOldStatus());
        row.setNewStatus(event.getNewStatus());
        row.setActorId(event.getActorId());
        row.setActorRole(event.getActorRole());
        row.setActorName(event.getActorName());
        row.setTitle(event.getTitle());
        row.setDescription(event.getDescription());
        row.setReferenceId(event.getReferenceId());
        row.setRelatedIds(new HashSet<>(event.getRelatedIds()));
        row.setMetadata(new HashMap<>(event.getMetadata()));
        return row;
    }
}
