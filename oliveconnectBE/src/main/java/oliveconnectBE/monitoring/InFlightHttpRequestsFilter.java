package oliveconnectBE.monitoring;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.atomic.LongAdder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class InFlightHttpRequestsFilter extends OncePerRequestFilter {

    private final LongAdder inFlight = new LongAdder();

    public InFlightHttpRequestsFilter(MeterRegistry meterRegistry) {
        Gauge.builder("oliveconnect.http.requests.in-flight", inFlight, LongAdder::sum)
            .description("HTTP requests currently being processed, excluding Actuator scrapes")
            .register(meterRegistry);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        inFlight.increment();
        try {
            filterChain.doFilter(request, response);
        } finally {
            inFlight.decrement();
        }
    }
}
