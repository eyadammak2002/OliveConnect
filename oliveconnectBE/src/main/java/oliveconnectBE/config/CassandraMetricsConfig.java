package oliveconnectBE.config;

import com.datastax.oss.driver.api.core.config.DefaultDriverOption;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import org.springframework.boot.cassandra.autoconfigure.CqlSessionBuilderCustomizer;
import org.springframework.boot.cassandra.autoconfigure.DriverConfigLoaderBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CassandraMetricsConfig {

    @Bean
    DriverConfigLoaderBuilderCustomizer cassandraDriverMetrics() {
        return builder -> builder
            .withString(
                DefaultDriverOption.METRICS_FACTORY_CLASS,
                "com.datastax.oss.driver.internal.metrics.micrometer.MicrometerMetricsFactory")
            .withStringList(
                DefaultDriverOption.METRICS_SESSION_ENABLED,
                List.of("cql-requests", "cql-client-timeouts", "connected-nodes", "bytes-sent", "bytes-received"));
    }

    @Bean
    CqlSessionBuilderCustomizer cassandraMetricsRegistry(MeterRegistry meterRegistry) {
        return builder -> builder.withMetricRegistry(meterRegistry);
    }
}
