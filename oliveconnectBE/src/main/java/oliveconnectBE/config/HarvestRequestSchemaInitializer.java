package oliveconnectBE.config;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.servererrors.InvalidQueryException;
import oliveconnectBE.dao.HarvestRequestLookupRepository;
import oliveconnectBE.dao.HarvestRequestQueueRepository;
import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestLookup;
import oliveconnectBE.entities.HarvestRequestQueue;
import oliveconnectBE.entities.HarvestRequestQueueKey;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class HarvestRequestSchemaInitializer implements ApplicationRunner {

    private final CqlSession cqlSession;
    private final HarvestRequestRepository harvestRequestRepository;
    private final HarvestRequestLookupRepository lookupRepository;
    private final HarvestRequestQueueRepository queueRepository;

    public HarvestRequestSchemaInitializer(CqlSession cqlSession,
                                           HarvestRequestRepository harvestRequestRepository,
                                           HarvestRequestLookupRepository lookupRepository,
                                           HarvestRequestQueueRepository queueRepository) {
        this.cqlSession = cqlSession;
        this.harvestRequestRepository = harvestRequestRepository;
        this.lookupRepository = lookupRepository;
        this.queueRepository = queueRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        addColumn("harvest_requests", "tour_id", "uuid");
        addColumn("harvest_requests", "scheduled_date", "timestamp");
        addColumn("harvest_requests", "tour_status", "text");
        addColumn("harvest_requests", "rejection_reason", "text");
        addColumn("harvest_requests", "urgency_reason", "text");
        addColumn("harvest_requests_queue", "urgency_reason", "text");
        for (String table : new String[] {"tours", "tours_all", "tours_by_team_leader"}) {
            addColumn(table, "tractor_id", "uuid");
            addColumn(table, "benne_ids", "list<uuid>");
            addColumn(table, "worker_ids", "list<uuid>");
        }
        for (HarvestRequest request : harvestRequestRepository.findAll()) {
            lookupRepository.save(new HarvestRequestLookup(request.getKey().getId(), request.getKey().getFarmerId()));
            HarvestRequestQueue row = new HarvestRequestQueue();
            Instant createdAt = request.getCreatedAt() == null ? Instant.EPOCH : request.getCreatedAt();
            row.setKey(new HarvestRequestQueueKey("ALL", createdAt, request.getKey().getId()));
            row.setFarmerId(request.getKey().getFarmerId());
            row.setOrchardId(request.getOrchardId());
            row.setRequestType(request.getRequestType());
            row.setStatus(request.getStatus());
            row.setPreferredDate(request.getPreferredDate());
            row.setEstimatedQuantityKg(request.getEstimatedQuantityKg());
            row.setNotes(request.getNotes());
            row.setUrgencyReason(request.getUrgencyReason());
            row.setUpdatedAt(request.getUpdatedAt());
            row.setTourId(request.getTourId());
            row.setScheduledDate(request.getScheduledDate());
            row.setTourStatus(request.getTourStatus());
            row.setRejectionReason(request.getRejectionReason());
            queueRepository.save(row);
        }
    }

    private void addColumn(String table, String name, String type) {
        try {
            cqlSession.execute("ALTER TABLE " + table + " ADD " + name + " " + type);
        } catch (InvalidQueryException ignored) {
        }
    }
}