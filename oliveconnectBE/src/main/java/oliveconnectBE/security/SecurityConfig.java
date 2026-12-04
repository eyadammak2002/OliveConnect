package oliveconnectBE.security;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.authentication.Http403ForbiddenEntryPoint;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    /** Origines autorisées (motifs séparés par des virgules), ex. http://localhost:4200,https://*.vercel.app */
    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                    // Renvoi interne vers /error après une exception : la requête d'origine a déjà été autorisée.
                    // Sans cette règle, toute erreur 500 était réécrite en 403 (le jeton n'est pas relu sur ce renvoi).
                    .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    .requestMatchers("/ws", "/ws/**").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/accept-invitation",
                            "/api/auth/registration-requests").permitAll()
                    .requestMatchers("/api/notifications/**").authenticated()
                    .requestMatchers("/api/weather/**").hasRole("FARMER")
                    .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                    .requestMatchers(HttpMethod.PUT, "/api/auth/me/language").authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/farmers/me").hasRole("FARMER")
                    .requestMatchers(HttpMethod.PUT, "/api/farmers/me").hasRole("FARMER")
                    .requestMatchers("/api/farmers", "/api/farmers/**").hasRole("ADMIN")
                    .requestMatchers("/api/orchards/map", "/api/orchards/map/**").hasAnyRole(
                            "ADMIN", "FARMER", "COLLECTION_MANAGER", "TEAM_LEADER", "LOGISTICS_MANAGER", "MILL_MANAGER")
                    .requestMatchers("/api/diagnoses/**").hasRole("FARMER")
                    //eyaboussarsar
                    .requestMatchers("/api/dashboard/farmer").hasRole("FARMER")
                    .requestMatchers("/api/orchards/**").hasRole("FARMER")
                        .requestMatchers(HttpMethod.GET, "/api/harvest-requests/my").hasRole("FARMER")
                        .requestMatchers(HttpMethod.GET, "/api/harvest-requests/availability",
                            "/api/harvest-requests/day-schedule").hasAnyRole("FARMER", "COLLECTION_MANAGER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/harvest-requests").hasRole("FARMER")
                        .requestMatchers(HttpMethod.PUT, "/api/harvest-requests/*").hasRole("FARMER")
                        .requestMatchers(HttpMethod.PATCH, "/api/harvest-requests/*/cancel").hasRole("FARMER")
                        .requestMatchers(HttpMethod.DELETE, "/api/harvest-requests/*").hasRole("FARMER")
                        .requestMatchers(HttpMethod.GET, "/api/harvest-requests", "/api/harvest-requests/approved")
                        .hasAnyRole("COLLECTION_MANAGER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/harvest-requests/*/approve",
                            "/api/harvest-requests/*/reject").hasRole("COLLECTION_MANAGER")
                        .requestMatchers("/api/harvest-requests/**").denyAll()
                        .requestMatchers(HttpMethod.POST, "/api/tours").hasRole("COLLECTION_MANAGER")
                        .requestMatchers(HttpMethod.PUT, "/api/tours/*").hasRole("COLLECTION_MANAGER")
                        .requestMatchers(HttpMethod.PATCH, "/api/tours/*/cancel").hasRole("COLLECTION_MANAGER")
                        .requestMatchers(HttpMethod.GET, "/api/tours/my").hasRole("TEAM_LEADER")
                        .requestMatchers(HttpMethod.GET, "/api/tours/team-leaders").hasRole("COLLECTION_MANAGER")
                        .requestMatchers(HttpMethod.GET, "/api/tours/calendar", "/api/tours/calendar-summary",
                            "/api/tours/planning-context").hasRole("COLLECTION_MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/tours/optimize-route").hasRole("COLLECTION_MANAGER")
                        .requestMatchers(HttpMethod.GET, "/api/tours").hasAnyRole("COLLECTION_MANAGER", "LOGISTICS_MANAGER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/tours/*/start", "/api/tours/*/complete",
                            "/api/tours/*/stops/*/harvest")
                        .hasRole("TEAM_LEADER")
                        .requestMatchers(HttpMethod.POST, "/api/tours/*/incidents").hasRole("TEAM_LEADER")
                        .requestMatchers(HttpMethod.PATCH, "/api/tours/*/pressoir-reception").hasRole("MILL_MANAGER")
                        .requestMatchers("/api/tours/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/api/harvest-monitoring").hasRole("ADMIN")
                        .requestMatchers("/api/harvest-monitoring/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/api/collection-supervision").hasRole("ADMIN")
                        .requestMatchers("/api/collection-supervision/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/api/admin/sharding").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/admin/stats").hasRole("ADMIN")
                        // Journal d'activité : lecture seule, administrateur uniquement (toute autre méthode refusée).
                        .requestMatchers(HttpMethod.GET, "/api/admin/activity-log").hasRole("ADMIN")
.requestMatchers("/api/admin/**").denyAll()
                        // Le contrôleur utilise le rôle actuel du profil pour calculer le périmètre.
                        .requestMatchers(HttpMethod.GET, "/api/stats/me").authenticated()
                        .requestMatchers("/api/stats/**").denyAll()
                    .requestMatchers(HttpMethod.GET, "/api/olive-varieties/active").hasRole("FARMER")
                    .requestMatchers("/api/olive-varieties/**").hasRole("ADMIN")
                    .requestMatchers("/api/users/invitations", "/api/users/**").hasRole("ADMIN")
                    .anyRequest().authenticated())
            // /api/admin/** : 401 sans authentification (403 reste la réponse par défaut des autres routes).
            .exceptionHandling(exceptions -> exceptions
                    .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                            PathPatternRequestMatcher.withDefaults().matcher("/api/admin/**"))
                    .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                            PathPatternRequestMatcher.withDefaults().matcher("/api/stats/**"))
                    .defaultAuthenticationEntryPointFor(new Http403ForbiddenEntryPoint(), AnyRequestMatcher.INSTANCE))
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration websocketConfig = new CorsConfiguration();
        websocketConfig.setAllowedOriginPatterns(allowedOrigins);
        websocketConfig.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        websocketConfig.setAllowedHeaders(List.of("*"));
        websocketConfig.setAllowCredentials(true);

        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Content-Disposition"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/ws", websocketConfig);
        source.registerCorsConfiguration("/ws/**", websocketConfig);
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}