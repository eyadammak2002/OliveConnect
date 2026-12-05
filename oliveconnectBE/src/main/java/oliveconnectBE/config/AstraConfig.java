package oliveconnectBE.config;

import com.datastax.oss.driver.api.core.CqlSessionBuilder;
import org.springframework.boot.cassandra.autoconfigure.CqlSessionBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;

@Configuration
public class AstraConfig {

    @Bean
    public CqlSessionBuilderCustomizer astraCustomizer() throws IOException {
        var bundle = new ClassPathResource("secure-connect-connectolive.zip").getInputStream();
        return (CqlSessionBuilder builder) -> builder.withCloudSecureConnectBundle(bundle);
    }
}
