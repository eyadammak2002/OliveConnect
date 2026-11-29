package oliveconnectBE.events;

import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.service.impl.TourProjectionWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Retard de collecte : une tournée encore « planifiée » au-delà du délai de tolérance après son heure prévue
 * produit un événement TOUR_DELAYED (une seule fois par tournée), notifié au responsable de collecte
 * et au chef d'équipe.
 */
@Component
public class TourDelayMonitor {

    private static final Logger log = LoggerFactory.getLogger(TourDelayMonitor.class);

    private final TourAllRepository tours;
    private final BusinessEventStore store;
    private final BusinessEventTracker tracker;
    private final ActionScope scope;
    private final Duration tolerance;

    public TourDelayMonitor(TourAllRepository tours, BusinessEventStore store, BusinessEventTracker tracker,
                            ActionScope scope, @Value("${app.tours.delay-tolerance:PT2H}") Duration tolerance) {
        this.tours = tours;
        this.store = store;
        this.tracker = tracker;
        this.scope = scope;
        this.tolerance = tolerance;
    }

    @Scheduled(initialDelayString = "${app.tours.delay-check-initial:PT2M}",
            fixedDelayString = "${app.tours.delay-check-interval:PT15M}")
    public void checkDelays() {
        Instant limit = Instant.now().minus(tolerance);
        try {
            for (TourAll row : tours.findByScope(TourProjectionWriter.ALL_SCOPE)) {
                if (row.getStatus() != TourStatus.PLANNED || row.getKey().getScheduledDate() == null
                        || !row.getKey().getScheduledDate().isBefore(limit)) {
                    continue;
                }
                if (store.hasEvent(row.getKey().getTourId(), "TOUR_DELAYED")) continue;
                long minutes = Duration.between(row.getKey().getScheduledDate(), Instant.now()).toMinutes();
                scope.runAsSystem(() -> tracker.tourDelayed(TourProjectionWriter.fromAll(row), minutes));
            }
        } catch (RuntimeException ex) {
            log.warn("Contrôle des retards de tournée impossible : {}", ex.getMessage());
        }
    }
}
