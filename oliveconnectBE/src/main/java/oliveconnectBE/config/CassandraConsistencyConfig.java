package oliveconnectBE.config;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.DefaultConsistencyLevel;
import com.datastax.oss.driver.api.core.cql.PreparedStatement;
import com.datastax.oss.driver.api.core.cql.ResultSet;
import com.datastax.oss.driver.api.core.cql.SimpleStatement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Override du consistency level par opération.
 *
 * Le niveau global est LOCAL_QUORUM (configuré dans CassandraMetricsConfig).
 * Ce composant permet de déroger ponctuellement :
 *
 *   executeAnalytics() → LOCAL_ONE   : lectures statistiques non critiques
 *                                      (plus rapide, cohérence éventuelle OK)
 *
 * Les repositories Spring Data Cassandra utilisent automatiquement LOCAL_QUORUM
 * sans modification — ce composant n'est utilisé que pour les requêtes
 * manuelles qui méritent LOCAL_ONE.
 *
 * Exemple d'appel :
 *   consistencyConfig.executeAnalytics(
 *       "SELECT count(*) FROM business_event_by_day WHERE event_day = ?", day);
 */
@Component
public class CassandraConsistencyConfig {

    private static final Logger log = LoggerFactory.getLogger(CassandraConsistencyConfig.class);

    private final CqlSession session;

    @Value("${spring.cassandra.keyspace-name}")
    private String keyspaceName;

    public CassandraConsistencyConfig(CqlSession session) {
        this.session = session;
    }

    // ─────────────────────────────────────────────────────────────
    // Vérification au démarrage
    // ─────────────────────────────────────────────────────────────

    @EventListener(ApplicationReadyEvent.class)
    public void verifyReplicationOnStartup() {
        detectAndLogDatacenter();
        verifyReplicationFactor(keyspaceName);
    }

    /**
     * Détecte le nom du datacenter Astra depuis le cluster connecté.
     * Le nom affiché dans les logs est la valeur exacte à mettre dans ASTRA_DB_REGION.
     */
    private void detectAndLogDatacenter() {
        session.getMetadata().getNodes().values().stream()
                .findFirst()
                .ifPresentOrElse(
                        node -> log.info("[Sharding] Datacenter Astra DB détecté : '{}' — "
                                + "utilisez cette valeur pour ASTRA_DB_REGION sur Render.",
                                node.getDatacenter()),
                        () -> log.warn("[Sharding] Aucun nœud disponible pour détecter le datacenter.")
                );
    }

    public void verifyReplicationFactor(String ks) {
        try {
            PreparedStatement ps = session.prepare(
                "SELECT replication FROM system_schema.keyspaces WHERE keyspace_name = ?");
            ResultSet rs = session.execute(ps.bind(ks));
            var row = rs.one();
            if (row != null) {
                Map<String, String> replication = row.getMap("replication", String.class, String.class);
                log.info("[Replication] Keyspace '{}' — stratégie : {}", ks, replication);
                boolean rfOk = replication.values().stream().anyMatch(v -> v.equals("3") || v.equals("3.0"));
                if (!rfOk) {
                    log.warn("[Replication] RF < 3 sur '{}' — haute disponibilité non garantie.", ks);
                }
            }
        } catch (Exception e) {
            // Astra DB managé restreint l'accès à system_schema — comportement attendu
            log.debug("[Replication] Vérification RF non disponible (Astra managé) : {}", e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Exécution avec consistency level explicite
    // ─────────────────────────────────────────────────────────────

    /**
     * LOCAL_ONE — lecture analytics (statistiques, rapports, monitoring).
     * Plus rapide que LOCAL_QUORUM : un seul replica suffit à répondre.
     */
    public ResultSet executeAnalytics(String cql, Object... values) {
        SimpleStatement stmt = SimpleStatement.newInstance(cql, values)
                .setConsistencyLevel(DefaultConsistencyLevel.LOCAL_ONE);
        return session.execute(stmt);
    }
}
