package oliveconnectBE.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * Active @PreAuthorize pour le module Resources & Analytics, sans modifier SecurityConfig
 * (fichier d'Eya Boussarsar). Les rôles de chaque contrôleur sont déclarés sur le contrôleur.
 */
@Configuration
@EnableMethodSecurity
public class ResourcesMethodSecurityConfig { }
