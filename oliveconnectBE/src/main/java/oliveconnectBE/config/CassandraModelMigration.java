package oliveconnectBE.config;

import com.datastax.oss.driver.api.core.CqlIdentifier;
import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.Row;
import com.datastax.oss.driver.api.core.metadata.schema.KeyspaceMetadata;
import com.datastax.oss.driver.api.core.metadata.schema.TableMetadata;
import com.datastax.oss.driver.api.core.servererrors.InvalidQueryException;
import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.RegistrationRequestRepository;
import oliveconnectBE.dao.ResourceRepository;
import oliveconnectBE.dao.TourRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.ResourceKey;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.AgriculturalStatus;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.service.impl.TourProjectionWriter;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static oliveconnectBE.entities.ResourceAttributes.BENNE_TYPE;
import static oliveconnectBE.entities.ResourceAttributes.BRAND;
import static oliveconnectBE.entities.ResourceAttributes.CAPACITY_TONS;
import static oliveconnectBE.entities.ResourceAttributes.EQUIPMENT_TYPE;
import static oliveconnectBE.entities.ResourceAttributes.LAST_RESTOCKED_AT;
import static oliveconnectBE.entities.ResourceAttributes.LOW_STOCK_THRESHOLD;
import static oliveconnectBE.entities.ResourceAttributes.MODEL;
import static oliveconnectBE.entities.ResourceAttributes.PHONE;
import static oliveconnectBE.entities.ResourceAttributes.QUANTITY;
import static oliveconnectBE.entities.ResourceAttributes.REGISTRATION_NUMBER;
import static oliveconnectBE.entities.ResourceAttributes.SPECIALTY;

/**
 * Migration du modèle Cassandra vers le modèle orienté requêtes (UDT, fusion 1-1, table polymorphe,
 * références étendues). {@code schema-action=create_if_not_exists} crée les nouvelles tables et les UDT
 * mais n'ajoute jamais de colonne à une table existante : les ALTER sont faits ici, puis chaque copie
 * de données n'est exécutée qu'une fois (table {@code schema_migrations}).
 * Les anciennes tables ne sont pas supprimées (voir src/main/resources/cql/nosql-refactoring.cql).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CassandraModelMigration implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(CassandraModelMigration.class);

    private final CqlSession session;
    private final CassandraConsistencyConfig consistencyConfig;
    private final ResourceRepository resourceRepository;
    private final RegistrationRequestRepository registrationRequestRepository;
    private final OrchardRepository orchardRepository;
    private final HarvestRequestRepository harvestRequestRepository;
    private final UserRepository userRepository;
    private final TourRepository tourRepository;
    private final TourProjectionWriter tourProjectionWriter;
    private final HarvestRequestService harvestRequestService;
    private final Duration notificationTtl;

    public CassandraModelMigration(CqlSession session,
                                   CassandraConsistencyConfig consistencyConfig,
                                   ResourceRepository resourceRepository,
                                   RegistrationRequestRepository registrationRequestRepository,
                                   OrchardRepository orchardRepository,
                                   HarvestRequestRepository harvestRequestRepository,
                                   UserRepository userRepository,
                                   TourRepository tourRepository,
                                   TourProjectionWriter tourProjectionWriter,
                                   HarvestRequestService harvestRequestService,
                                   @Value("${app.notifications.ttl:P90D}") Duration notificationTtl) {
        this.session = session;
        this.consistencyConfig = consistencyConfig;
        this.resourceRepository = resourceRepository;
        this.registrationRequestRepository = registrationRequestRepository;
        this.orchardRepository = orchardRepository;
        this.harvestRequestRepository = harvestRequestRepository;
        this.userRepository = userRepository;
        this.tourRepository = tourRepository;
        this.tourProjectionWriter = tourProjectionWriter;
        this.harvestRequestService = harvestRequestService;
        this.notificationTtl = notificationTtl;
    }

    @Override
    public void run(ApplicationArguments args) {
        consistencyConfig.verifyReplicationFactor("oliveconnect");
        createTypes();
        addColumns();
        execute("ALTER TABLE notifications WITH default_time_to_live = " + notificationTtl.toSeconds());
        execute("CREATE TABLE IF NOT EXISTS schema_migrations (id text PRIMARY KEY, applied_at timestamp)");

        migrateOnce("2026-11-resources-polymorphic", this::migrateResources);
        migrateOnce("2026-11-registration-details-merge", this::migrateRegistrationDetails);
        migrateOnce("2026-11-extended-references", this::migrateExtendedReferences);
        migrateOnce("2026-11-tour-stops", this::migrateTourStops);
    }

    // ------------------------------------------------------------------ schéma

    private void createTypes() {
        execute("CREATE TYPE IF NOT EXISTS tour_stop (request_id uuid, orchard_id uuid, orchard_name text, "
                + "farmer_name text, latitude double, longitude double, estimated_quantity double, "
                + "harvested_quantity double, status text, stop_order int)");
        execute("CREATE TYPE IF NOT EXISTS resource_snapshot (resource_id uuid, name_or_matricule text, category text)");
        execute("CREATE TYPE IF NOT EXISTS alert_summary (diagnosis_id uuid, alert_type text, description text, "
                + "created_at timestamp, status text)");
    }

    private void addColumns() {
        for (String table : new String[] {"harvest_requests", "harvest_requests_queue"}) {
            addColumn(table, "farmer_name", "text");
            addColumn(table, "orchard_name", "text");
            addColumn(table, "olive_variety_name", "text");
            addColumn(table, "latitude", "double");
            addColumn(table, "longitude", "double");
        }
        for (String table : new String[] {"tours", "tours_all", "tours_by_team_leader"}) {
            addColumn(table, "team_leader_name", "text");
            addColumn(table, "stops", "list<frozen<tour_stop>>");
            addColumn(table, "assigned_resources", "list<frozen<resource_snapshot>>");
            addColumn(table, "pressoir_id", "uuid");
            addColumn(table, "pressoir_name", "text");
        }
        // Préférence de langue de l'interface (fr / en) ; null = non choisie. Colonne additive, sans effet sur l'existant.
        addColumn("users", "preferred_language", "text");
        addColumn("orchards", "farmer_name", "text");
        addColumn("orchards", "olive_variety_name", "text");
        addColumn("orchards", "recent_alerts", "list<frozen<alert_summary>>");

        addColumn("registration_requests", "first_name", "text");
        addColumn("registration_requests", "last_name", "text");
        addColumn("registration_requests", "phone", "text");
        addColumn("registration_requests", "agricultural_status", "text");
        addColumn("registration_requests", "farm_name", "text");
        addColumn("registration_requests", "governorate", "text");
        addColumn("registration_requests", "delegation", "text");
        addColumn("registration_requests", "farm_address", "text");
        addColumn("registration_requests", "total_area_hectares", "decimal");
        addColumn("registration_requests", "orchard_count", "int");
        addColumn("registration_requests", "olive_varieties", "text");
        addColumn("registration_requests", "olive_tree_count", "int");
        addColumn("registration_requests", "supporting_document_key", "text");

        for (String table : new String[] {"receipts_by_tour", "receipts_by_mill_day"}) {
            addColumn(table, "status", "text");
            addColumn(table, "status_reason", "text");
            addColumn(table, "updated_at", "timestamp");
            addColumn(table, "updated_by", "uuid");
        }
        addColumn("notifications", "target_route", "text");
        addColumn("notifications", "entity_type", "text");
        addColumn("notifications", "entity_id", "uuid");
        // Notifications Forward / Backward : expéditeur, sens, priorité, transition, motif et action attendue.
        addColumn("notifications", "sender_id", "uuid");
        addColumn("notifications", "sender_name", "text");
        addColumn("notifications", "direction", "text");
        addColumn("notifications", "priority", "text");
        addColumn("notifications", "action", "text");
        addColumn("notifications", "previous_status", "text");
        addColumn("notifications", "new_status", "text");
        addColumn("notifications", "reason", "text");
        addColumn("notifications", "expected_action", "text");
        addColumn("notifications", "read_at", "timestamp");
    }

    private void addColumn(String table, String name, String type) {
        Optional<TableMetadata> metadata = table(table);
        if (metadata.isEmpty() || metadata.get().getColumn(name).isPresent()) {
            return;
        }
        execute("ALTER TABLE " + table + " ADD " + name + " " + type);
    }

    // ------------------------------------------------------------------ données

    private void migrateResources() {
        copyLegacyResources("tractors", ResourceCategory.TRACTOR, (row, resource) -> {
            resource.setNameOrMatricule(row.getString("reference"));
            resource.putAttribute(BRAND, row.getString("brand"));
            resource.putAttribute(MODEL, row.getString("model"));
            resource.putAttribute(REGISTRATION_NUMBER, row.getString("registration_number"));
        });
        copyLegacyResources("bennes", ResourceCategory.BENNE, (row, resource) -> {
            resource.setNameOrMatricule(row.getString("reference"));
            resource.putAttribute(BENNE_TYPE, row.getString("type"));
            resource.putAttribute(CAPACITY_TONS, row.isNull("capacity") ? null : row.getDouble("capacity"));
            resource.putAttribute(REGISTRATION_NUMBER, row.getString("registration_number"));
        });
        copyLegacyResources("workers", ResourceCategory.WORKER, (row, resource) -> {
            resource.setNameOrMatricule(row.getString("full_name"));
            resource.putAttribute(PHONE, row.getString("phone"));
            resource.putAttribute(SPECIALTY, row.getString("skill"));
        });
        copyLegacyResources("equipment", ResourceCategory.EQUIPMENT, (row, resource) -> {
            resource.setNameOrMatricule(row.getString("reference"));
            resource.putAttribute(EQUIPMENT_TYPE, row.getString("type"));
            resource.putAttribute(QUANTITY, row.isNull("quantity") ? 0 : row.getInt("quantity"));
            resource.putAttribute(LOW_STOCK_THRESHOLD,
                    row.isNull("low_stock_threshold") ? 0 : row.getInt("low_stock_threshold"));
            resource.putAttribute(LAST_RESTOCKED_AT, row.getInstant("last_restocked_at"));
        });
    }

    private void copyLegacyResources(String table, ResourceCategory category,
                                     java.util.function.BiConsumer<Row, Resource> mapper) {
        Optional<TableMetadata> metadata = table(table);
        if (metadata.isEmpty()) return;
        boolean hasAvailable = metadata.get().getColumn("available").isPresent();
        int count = 0;
        for (Row row : session.execute("SELECT * FROM " + table)) {
            Resource resource = new Resource(category, row.getUuid("id"));
            mapper.accept(row, resource);
            boolean available = !hasAvailable || row.isNull("available") || row.getBoolean("available");
            resource.setStatus(available ? Resource.STATUS_AVAILABLE : Resource.STATUS_UNAVAILABLE);
            resource.setCreatedAt(row.getInstant("created_at"));
            resourceRepository.save(resource);
            count++;
        }
        logger.info("Migration : {} ligne(s) copiée(s) de {} vers resources ({}).", count, table, category);
    }

    private void migrateRegistrationDetails() {
        if (table("registration_request_details").isEmpty()) return;
        for (Row row : session.execute("SELECT * FROM registration_request_details")) {
            registrationRequestRepository.findById(row.getString("email")).ifPresent(request -> {
                request.setFirstName(row.getString("first_name"));
                request.setLastName(row.getString("last_name"));
                request.setPhone(row.getString("phone"));
                String status = row.getString("agricultural_status");
                request.setAgriculturalStatus(status == null ? null : AgriculturalStatus.valueOf(status));
                request.setFarmName(row.getString("farm_name"));
                request.setGovernorate(row.getString("governorate"));
                request.setDelegation(row.getString("delegation"));
                request.setFarmAddress(row.getString("farm_address"));
                request.setTotalAreaHectares(row.getBigDecimal("total_area_hectares"));
                request.setOrchardCount(row.isNull("orchard_count") ? null : row.getInt("orchard_count"));
                request.setOliveVarieties(row.getString("olive_varieties"));
                request.setOliveTreeCount(row.isNull("olive_tree_count") ? null : row.getInt("olive_tree_count"));
                request.setSupportingDocumentKey(row.getString("supporting_document_key"));
                registrationRequestRepository.save(request);
            });
        }
    }

    private void migrateExtendedReferences() {
        Map<UUID, String> userNames = userRepository.findAll().stream()
                .filter(user -> user.getFullName() != null)
                .collect(Collectors.toMap(User::getId, User::getFullName, (a, b) -> a));
        List<Orchard> orchards = orchardRepository.findAll();
        for (Orchard orchard : orchards) {
            orchard.setFarmerName(userNames.get(orchard.getKey().getFarmerId()));
            if (orchard.getOliveVarietyName() == null) orchard.setOliveVarietyName(orchard.getOliveVarieties());
            orchardRepository.save(orchard);
        }
        Map<OrchardKey, Orchard> orchardsByKey = orchards.stream()
                .collect(Collectors.toMap(Orchard::getKey, Function.identity(), (a, b) -> a));
        for (HarvestRequest request : harvestRequestRepository.findAll()) {
            UUID farmerId = request.getKey().getFarmerId();
            request.setFarmerName(userNames.get(farmerId));
            Orchard orchard = orchardsByKey.get(new OrchardKey(farmerId, request.getOrchardId()));
            if (orchard != null) {
                request.setOrchardName(orchard.getName());
                request.setOliveVarietyName(orchard.getOliveVarietyName());
                request.setLatitude(orchard.getLatitude());
                request.setLongitude(orchard.getLongitude());
            }
            harvestRequestService.saveAndIndex(request);
        }
    }

    /** Reconstruit les étapes et ressources imbriquées depuis les anciennes colonnes d'identifiants. */
    private void migrateTourStops() {
        Optional<TableMetadata> tours = table("tours");
        if (tours.isEmpty() || tours.get().getColumn("harvest_request_ids").isEmpty()) return;
        boolean hasResources = tours.get().getColumn("tractor_id").isPresent();
        Map<UUID, String> userNames = userRepository.findAll().stream()
                .filter(user -> user.getFullName() != null)
                .collect(Collectors.toMap(User::getId, User::getFullName, (a, b) -> a));
        for (Tour tour : tourRepository.findAll()) {
            Row legacy = session.execute(session.prepare(
                    "SELECT * FROM tours WHERE id = ?").bind(tour.getId())).one();
            if (legacy == null) continue;
            tour.setTeamLeaderName(userNames.get(tour.getTeamLeaderId()));
            tour.setStops(legacyStops(legacy.getList("harvest_request_ids", UUID.class)));
            List<ResourceSnapshot> assigned = new ArrayList<>();
            if (hasResources) {
                if (!legacy.isNull("tractor_id")) {
                    snapshot(ResourceCategory.TRACTOR, legacy.getUuid("tractor_id")).ifPresent(assigned::add);
                }
                for (UUID id : legacy.getList("benne_ids", UUID.class)) {
                    snapshot(ResourceCategory.BENNE, id).ifPresent(assigned::add);
                }
                for (UUID id : legacy.getList("worker_ids", UUID.class)) {
                    snapshot(ResourceCategory.WORKER, id).ifPresent(assigned::add);
                }
            }
            tour.setAssignedResources(assigned);
            tourProjectionWriter.save(tour, null);
        }
    }

    private List<TourStop> legacyStops(List<UUID> requestIds) {
        List<TourStop> stops = new ArrayList<>();
        int order = 1;
        for (UUID requestId : requestIds) {
            HarvestRequest request;
            try {
                request = harvestRequestService.getByRequestId(requestId);
            } catch (RuntimeException ex) {
                logger.warn("Migration : demande {} introuvable, étape ignorée.", requestId);
                continue;
            }
            HarvestRequestStatus status = request.getStatus();
            stops.add(TourStop.builder()
                    .requestId(requestId)
                    .orchardId(request.getOrchardId())
                    .orchardName(request.getOrchardName())
                    .farmerName(request.getFarmerName())
                    .latitude(request.getLatitude())
                    .longitude(request.getLongitude())
                    .estimatedQuantity(request.getEstimatedQuantityKg() == null ? null
                            : request.getEstimatedQuantityKg().doubleValue())
                    .status(status)
                    .stopOrder(order++)
                    .build());
        }
        return stops;
    }

    private Optional<ResourceSnapshot> snapshot(ResourceCategory category, UUID id) {
        return resourceRepository.findById(new ResourceKey(category, id))
                .map(resource -> new ResourceSnapshot(id, resource.getNameOrMatricule(), category));
    }

    // ------------------------------------------------------------------ utilitaires

    private void migrateOnce(String id, Runnable migration) {
        Row applied = session.execute(session.prepare(
                "SELECT id FROM schema_migrations WHERE id = ?").bind(id)).one();
        if (applied != null) return;
        logger.info("Migration Cassandra {} en cours…", id);
        migration.run();
        session.execute(session.prepare("INSERT INTO schema_migrations (id, applied_at) VALUES (?, ?)")
                .bind(id, Instant.now()));
        logger.info("Migration Cassandra {} terminée.", id);
    }

    private Optional<TableMetadata> table(String name) {
        Optional<CqlIdentifier> keyspace = session.getKeyspace();
        if (keyspace.isEmpty()) return Optional.empty();
        return session.getMetadata().getKeyspace(keyspace.get()).flatMap(ks -> tableIn(ks, name));
    }

    private static Optional<TableMetadata> tableIn(KeyspaceMetadata keyspace, String name) {
        return keyspace.getTable(name);
    }

    private void execute(String cql) {
        try {
            session.execute(cql);
        } catch (InvalidQueryException ex) {
            logger.debug("CQL ignoré ({}) : {}", ex.getMessage(), cql);
        }
    }
}