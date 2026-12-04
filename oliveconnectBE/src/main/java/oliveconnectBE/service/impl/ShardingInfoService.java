package oliveconnectBE.service.impl;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.metadata.Node;
import com.datastax.oss.driver.api.core.metadata.TokenMap;
import com.datastax.oss.driver.api.core.metadata.token.TokenRange;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * ShardingInfoService — exposition des métriques de distribution du token ring Cassandra.
 *
 * Approche professionnelle :
 *   - Utilise l'API metadata du driver (pas de COUNT(*) = pas de full scan)
 *   - Rafraîchit les métriques toutes les 5 minutes via @Scheduled
 *   - Expose les métriques dans Prometheus/Grafana via Micrometer Gauge
 *   - Thread-safe via AtomicInteger et ConcurrentHashMap
 *
 * Ce service ne fait aucune requête CQL sur les tables métier.
 * Il lit uniquement les métadonnées du cluster (token ring, topologie).
 */
@Service
public class ShardingInfoService {

    private static final Logger log = LoggerFactory.getLogger(ShardingInfoService.class);

    private final CqlSession session;
    private final MeterRegistry meterRegistry;

    @Value("${spring.cassandra.keyspace-name}")
    private String keyspaceName;

    // Cache thread-safe — rafraîchi périodiquement, jamais recalculé à chaque appel HTTP
    private final Map<String, NodeShardStats> nodeStatsCache = new ConcurrentHashMap<>();
    private final AtomicInteger totalNodes        = new AtomicInteger(0);
    private final AtomicInteger totalTokenRanges  = new AtomicInteger(0);
    private volatile Instant lastRefresh          = Instant.EPOCH;
    private volatile boolean gaugesRegistered     = false;

    public ShardingInfoService(CqlSession session, MeterRegistry meterRegistry) {
        this.session = session;
        this.meterRegistry = meterRegistry;
    }

    // ─────────────────────────────────────────────────────────────
    // Initialisation
    // ─────────────────────────────────────────────────────────────

    @PostConstruct
    public void init() {
        registerGauges();
        refresh();
    }

    /**
     * Enregistre les Gauges Micrometer une seule fois.
     * Les valeurs sont lues depuis les AtomicInteger — Micrometer interroge ces
     * références périodiquement plutôt que d'appeler une méthode à chaque scrape.
     */
    private void registerGauges() {
        if (gaugesRegistered) return;

        Gauge.builder("cassandra.sharding.nodes.total", totalNodes, AtomicInteger::get)
                .description("Nombre de nœuds Cassandra actifs dans le cluster")
                .register(meterRegistry);

        Gauge.builder("cassandra.sharding.token_ranges.total", totalTokenRanges, AtomicInteger::get)
                .description("Nombre de token ranges (shards) dans le token ring Cassandra")
                .register(meterRegistry);

        gaugesRegistered = true;
        log.info("[Sharding] Gauges Prometheus enregistrées.");
    }

    // ─────────────────────────────────────────────────────────────
    // Rafraîchissement périodique — toutes les 5 minutes
    // ─────────────────────────────────────────────────────────────

    @Scheduled(fixedDelay = 300_000)
    public void refresh() {
        try {
            var metadata = session.getMetadata();
            var tokenMapOpt = metadata.getTokenMap();

            // Topologie — nœuds actifs
            Map<UUID, Node> nodes = metadata.getNodes();
            totalNodes.set(nodes.size());

            if (tokenMapOpt.isEmpty()) {
                log.debug("[Sharding] Token map non disponible (Astra DB managé — normal).");
                buildFallbackStats(nodes);
                return;
            }

            TokenMap tokenMap = tokenMapOpt.get();
            Set<TokenRange> allRanges = tokenMap.getTokenRanges();
            totalTokenRanges.set(allRanges.size());

            // Distribution des token ranges par nœud
            Map<String, NodeShardStats> updated = new LinkedHashMap<>();
            for (Node node : nodes.values()) {
                Set<TokenRange> nodeRanges = tokenMap.getTokenRanges(node);
                double coveragePct = allRanges.isEmpty() ? 0.0
                        : (nodeRanges.size() * 100.0) / allRanges.size();

                updated.put(nodeId(node), new NodeShardStats(
                        nodeId(node),
                        node.getDatacenter(),
                        node.getRack(),
                        node.getState().name(),
                        nodeRanges.size(),
                        coveragePct
                ));
            }

            nodeStatsCache.clear();
            nodeStatsCache.putAll(updated);
            lastRefresh = Instant.now();

            log.info("[Sharding] Token ring rafraîchi — {} nœuds, {} token ranges.", nodes.size(), allRanges.size());

        } catch (Exception e) {
            log.warn("[Sharding] Rafraîchissement échoué : {}", e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────
    // API publique
    // ─────────────────────────────────────────────────────────────

    /**
     * Retourne un snapshot de la distribution des shards.
     * Données issues du cache — aucune requête CQL.
     */
    public ShardingSnapshot getSnapshot() {
        return new ShardingSnapshot(
                keyspaceName,
                totalNodes.get(),
                totalTokenRanges.get(),
                List.copyOf(nodeStatsCache.values()),
                partitionKeyDocumentation(),
                lastRefresh
        );
    }

    // ─────────────────────────────────────────────────────────────
    // Fallback Astra DB (token map restreinte sur cluster managé)
    // ─────────────────────────────────────────────────────────────

    private void buildFallbackStats(Map<UUID, Node> nodes) {
        nodeStatsCache.clear();
        for (Node node : nodes.values()) {
            nodeStatsCache.put(nodeId(node), new NodeShardStats(
                    nodeId(node),
                    node.getDatacenter(),
                    node.getRack(),
                    node.getState().name(),
                    -1,   // non disponible sur Astra managé
                    -1.0
            ));
        }
        lastRefresh = Instant.now();
    }

    // ─────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────

    private static String nodeId(Node node) {
        return node.getHostId() != null ? node.getHostId().toString()
                : node.getBroadcastAddress().map(Object::toString).orElse("unknown");
    }

    /**
     * Documentation des partition keys du projet — invariante, pas besoin de requête CQL.
     * Chaque partition key détermine sur quel nœud les données sont placées.
     */
    private static Map<String, String> partitionKeyDocumentation() {
        Map<String, String> doc = new LinkedHashMap<>();
        doc.put("diagnosis",                "farmer_id  — toutes les données d'un fermier sur un nœud");
        doc.put("harvest_request",          "farmer_id  — idem");
        doc.put("harvest_request_queue",    "scope      — PENDING / REGION / MILL partitionnés séparément");
        doc.put("incident",                 "scope      — partitionné par portée géographique");
        doc.put("business_event_by_day",    "event_day  — time-series, un nœud par jour");
        doc.put("business_event_by_entity", "timeline_id — par entité métier");
        return Collections.unmodifiableMap(doc);
    }

    // ─────────────────────────────────────────────────────────────
    // Value objects (records Java 16+)
    // ─────────────────────────────────────────────────────────────

    public record NodeShardStats(
            String nodeId,
            String datacenter,
            String rack,
            String state,
            int    tokenRanges,
            double coveragePct
    ) {}

    public record ShardingSnapshot(
            String                  keyspace,
            int                     totalNodes,
            int                     totalTokenRanges,
            List<NodeShardStats>    nodes,
            Map<String, String>     partitionKeys,
            Instant                 lastRefresh
    ) {}
}
