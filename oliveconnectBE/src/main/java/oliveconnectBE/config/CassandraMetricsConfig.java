package oliveconnectBE.config;

import com.datastax.oss.driver.api.core.config.DefaultDriverOption;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.cassandra.autoconfigure.CqlSessionBuilderCustomizer;
import org.springframework.boot.cassandra.autoconfigure.DriverConfigLoaderBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class CassandraMetricsConfig {

    // ─────────────────────────────────────────────────────────────
    // Replication & Sharding + Métriques — un seul customizer
    //
    // DriverConfigLoaderBuilderCustomizer est le seul mécanisme
    // compatible avec Spring Boot Cassandra autoconfigure.
    // Tout ajout ici s'applique au même CqlSession que le secure bundle Astra.
    // ─────────────────────────────────────────────────────────────
    @Bean
    DriverConfigLoaderBuilderCustomizer cassandraDriverConfig(
            @Value("${ASTRA_DB_REGION:us-east-2}") String localDatacenter) {
        return builder -> builder

            // ── SHARDING : Token-Aware Load Balancing ─────────────────
            // Datacenter confirmé via : SELECT data_center FROM system.local → us-east-2
            // Le driver envoie chaque requête directement au nœud qui détient la partition.
            .withString(DefaultDriverOption.LOAD_BALANCING_LOCAL_DATACENTER, localDatacenter)

            // ── REPLICATION : Consistency Level global ────────────────
            // LOCAL_QUORUM = majorité du datacenter local (2/3 réplicas).
            // Garantit qu'une panne d'un nœud Astra est transparente.
            .withString(DefaultDriverOption.REQUEST_CONSISTENCY, "LOCAL_QUORUM")
            .withString(DefaultDriverOption.REQUEST_SERIAL_CONSISTENCY, "LOCAL_SERIAL")

            // ── REPLICATION : Speculative Execution ───────────────────
            // Si un replica tarde > 500 ms, le driver consulte un 2ème
            // en parallèle. Le premier qui répond gagne.
            .withString(DefaultDriverOption.SPECULATIVE_EXECUTION_POLICY_CLASS,
                        "ConstantSpeculativeExecutionPolicy")
            .withInt(DefaultDriverOption.SPECULATIVE_EXECUTION_MAX, 2)
            .withDuration(DefaultDriverOption.SPECULATIVE_EXECUTION_DELAY,
                          java.time.Duration.ofMillis(500))

            // ── REPLICATION : Retry Policy ────────────────────────────
            // Rejoue automatiquement sur un autre replica en cas d'erreur passagère.
            .withString(DefaultDriverOption.RETRY_POLICY_CLASS, "DefaultRetryPolicy")

            // ── RÉSILIENCE : Reconnexion exponentielle ────────────────
            .withString(DefaultDriverOption.RECONNECTION_POLICY_CLASS,
                        "ExponentialReconnectionPolicy")
            .withDuration(DefaultDriverOption.RECONNECTION_BASE_DELAY,
                          java.time.Duration.ofSeconds(1))
            .withDuration(DefaultDriverOption.RECONNECTION_MAX_DELAY,
                          java.time.Duration.ofSeconds(60))

            // ── POOL DE CONNEXIONS ────────────────────────────────────
            .withInt(DefaultDriverOption.CONNECTION_MAX_REQUESTS, 1024)
            .withInt(DefaultDriverOption.CONNECTION_POOL_LOCAL_SIZE, 2)

            // ── MÉTRIQUES : Prometheus via Micrometer ─────────────────
            .withString(DefaultDriverOption.METRICS_FACTORY_CLASS,
                        "com.datastax.oss.driver.internal.metrics.micrometer.MicrometerMetricsFactory")
            .withStringList(DefaultDriverOption.METRICS_SESSION_ENABLED, List.of(
                        "cql-requests", "cql-client-timeouts",
                        "connected-nodes", "bytes-sent", "bytes-received"))
            .withStringList(DefaultDriverOption.METRICS_SESSION_CQL_REQUESTS_SLO, List.of(
                        "10 milliseconds", "50 milliseconds", "100 milliseconds", "250 milliseconds",
                        "500 milliseconds", "1 second", "2 seconds", "5 seconds",
                        "10 seconds", "20 seconds", "30 seconds"))
            .withString(DefaultDriverOption.METRICS_SESSION_CQL_REQUESTS_HIGHEST, "35 seconds")
            .withStringList(DefaultDriverOption.METRICS_NODE_ENABLED, List.of(
                        "pool.open-connections", "pool.available-streams", "pool.in-flight",
                        "retries.total", "errors.request.unsent", "errors.request.aborted",
                        "errors.request.read-timeouts", "errors.request.write-timeouts",
                        "errors.request.unavailables"));
    }

    @Bean
    CqlSessionBuilderCustomizer cassandraMetricsRegistry(MeterRegistry meterRegistry) {
        return builder -> builder.withMetricRegistry(meterRegistry);
    }
}
