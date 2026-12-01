package oliveconnectBE.service.impl;

import oliveconnectBE.entities.BusinessEventByEntity;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.events.BusinessEventStore;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Durée réelle des tournées terminées : de l'événement TOUR_STARTED le plus récent à la clôture (TOUR_COMPLETED),
 * lus dans l'historique métier. Les tournées sans l'un des deux horodatages sont ignorées.
 */
@Component
public class TourDurations {

    private static final int TIMELINE_LIMIT = 200;

    private final BusinessEventStore eventStore;

    public TourDurations(BusinessEventStore eventStore) {
        this.eventStore = eventStore;
    }

    /** Durées en secondes des {@code max} tournées terminées les plus récentes. */
    public List<Long> completedDurationsSeconds(Collection<Tour> tours, int max) {
        return tours.stream()
                .filter(tour -> tour.getStatus() == TourStatus.COMPLETED)
                .sorted(Comparator.comparing(Tour::getScheduledDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(max)
                .map(this::durationSeconds)
                .filter(Objects::nonNull)
                .toList();
    }

    /** Moyenne en minutes (arrondie à 0,01), null sans mesure. */
    public static Double averageMinutes(List<Long> seconds) {
        if (seconds.isEmpty()) return null;
        double average = seconds.stream().mapToLong(Long::longValue).average().orElse(0) / 60.0;
        return Math.round(average * 100) / 100.0;
    }

    Long durationSeconds(Tour tour) {
        Instant started = null;
        Instant completed = null;
        for (BusinessEventByEntity event : eventStore.timeline(tour.getId(), TIMELINE_LIMIT)) {
            if (!tour.getId().equals(event.getEntityId()) || event.getKey() == null) continue;
            Instant at = event.getKey().getCreatedAt();
            if ("TOUR_STARTED".equals(event.getEventType()) && (started == null || at.isAfter(started))) started = at;
            if ("TOUR_COMPLETED".equals(event.getEventType()) && (completed == null || at.isAfter(completed))) completed = at;
        }
        if (started == null || completed == null || !completed.isAfter(started)) return null;
        return Duration.between(started, completed).getSeconds();
    }
}
