package oliveconnectBE.service.impl;

import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.IncidentRepository;
import oliveconnectBE.dao.ReceiptByTourRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.dto.BusinessEventDtos.BusinessEventResponse;
import oliveconnectBE.dto.BusinessEventDtos.CollectionSummary;
import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.Incident;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.IncidentStatus;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.events.BusinessEventStore;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Historique métier et indicateurs du tableau de bord du responsable de collecte. */
@Service
public class ActivityService {

    private static final int MAX_LIMIT = 200;

    private final BusinessEventStore store;
    private final HarvestRequestQueueRepository queue;
    private final TourAllRepository tours;
    private final IncidentRepository incidents;
    private final ReceiptByTourRepository receipts;

    public ActivityService(BusinessEventStore store, HarvestRequestQueueRepository queue, TourAllRepository tours,
                           IncidentRepository incidents, ReceiptByTourRepository receipts) {
        this.store = store;
        this.queue = queue;
        this.tours = tours;
        this.incidents = incidents;
        this.receipts = receipts;
    }

    public List<BusinessEventResponse> recent(int limit) {
        return store.recent(Math.max(1, Math.min(limit, MAX_LIMIT))).stream()
                .map(e -> BusinessEventResponse.of(e.getKey().getEventId(), e.getKey().getCreatedAt(), e))
                .toList();
    }

    public List<BusinessEventResponse> timeline(UUID entityId, int limit) {
        return store.timeline(entityId, Math.max(1, Math.min(limit, MAX_LIMIT))).stream()
                .map(e -> BusinessEventResponse.of(e.getKey().getEventId(), e.getKey().getCreatedAt(), e))
                .toList();
    }

    public CollectionSummary summary() {
        List<HarvestRequestQueue> requests = queue.findByScope("ALL");
        long pending = requests.stream().filter(r -> r.getStatus() == HarvestRequestStatus.PENDING).count();
        long urgent = requests.stream().filter(r -> r.getStatus() == HarvestRequestStatus.PENDING
                && r.getRequestType() == HarvestRequestType.URGENT).count();

        var lastWeek = store.since(Instant.now().minus(Duration.ofDays(7)), 2000);
        long modified = lastWeek.stream().filter(e -> "HARVEST_REQUEST_UPDATED".equals(e.getEventType())).count();
        long cancelled = lastWeek.stream().filter(e -> "HARVEST_REQUEST_CANCELLED".equals(e.getEventType())).count();

        List<TourAll> all = tours.findByScope(TourProjectionWriter.ALL_SCOPE);
        long planned = count(all, TourStatus.PLANNED);
        long running = count(all, TourStatus.IN_PROGRESS);
        long completed = count(all, TourStatus.COMPLETED);
        double harvested = 0;
        long orchardsDone = 0;
        long orchardsRunning = 0;
        long deliveriesPending = 0;
        long deliveriesReceived = 0;
        for (TourAll tour : all) {
            List<TourStop> stops = tour.getStops() == null ? List.of() : tour.getStops();
            if (tour.getStatus() == TourStatus.COMPLETED) {
                harvested += tour.getHarvestedQuantityKg() != null ? tour.getHarvestedQuantityKg()
                        : stops.stream().mapToDouble(s -> s.getHarvestedQuantity() == null ? 0 : s.getHarvestedQuantity()).sum();
            } else if (tour.getStatus() == TourStatus.IN_PROGRESS) {
                harvested += stops.stream().mapToDouble(s -> s.getHarvestedQuantity() == null ? 0 : s.getHarvestedQuantity()).sum();
                orchardsRunning += stops.size();
            }
            if (tour.getStatus() == TourStatus.COMPLETED || tour.getStatus() == TourStatus.IN_PROGRESS) {
                orchardsDone += stops.stream().filter(s -> s.getStatus() == HarvestRequestStatus.COMPLETED).count();
                boolean received = !receipts.findByTour(tour.getKey().getTourId()).isEmpty();
                if (received) deliveriesReceived++;
                else if (tour.getStatus() == TourStatus.COMPLETED) deliveriesPending++;
            }
        }
        long openIncidents = incidents.findByScope(Incident.SCOPE).stream()
                .filter(i -> i.getStatus() == IncidentStatus.OPEN || i.getStatus() == IncidentStatus.IN_PROGRESS)
                .count();
        return new CollectionSummary(pending, urgent, modified, cancelled, planned, running, completed, harvested,
                orchardsDone, orchardsRunning, openIncidents, deliveriesPending, deliveriesReceived, Instant.now());
    }

    private static long count(List<TourAll> tours, TourStatus status) {
        return tours.stream().filter(t -> t.getStatus() == status).count();
    }
}
