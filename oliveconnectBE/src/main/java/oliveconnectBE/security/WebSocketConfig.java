package oliveconnectBE.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import oliveconnectBE.entities.enums.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.List;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtStompChannelInterceptor jwtStompChannelInterceptor;

    private final List<String> allowedOrigins;

    public WebSocketConfig(JwtStompChannelInterceptor jwtStompChannelInterceptor,
                           @Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
        this.jwtStompChannelInterceptor = jwtStompChannelInterceptor;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(allowedOrigins.toArray(String[]::new))
                .withSockJS();
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(jwtStompChannelInterceptor);
    }

    @Component
    public static class JwtStompChannelInterceptor implements ChannelInterceptor {

        private final JwtService jwtService;

        public JwtStompChannelInterceptor(JwtService jwtService) {
            this.jwtService = jwtService;
        }

        @Override
        public Message<?> preSend(Message<?> message, MessageChannel channel) {
            StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
            if (accessor == null) {
                throw new AccessDeniedException("Frame STOMP invalide.");
            }

            if (StompCommand.CONNECT.equals(accessor.getCommand())) {
                authenticate(accessor);
            } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                if (accessor.getUser() == null
                        || !"/user/queue/notifications".equals(accessor.getDestination())) {
                    throw new AccessDeniedException("Abonnement STOMP non autorisé.");
                }
            } else if (StompCommand.SEND.equals(accessor.getCommand())) {
                throw new AccessDeniedException("Les messages STOMP entrants ne sont pas autorisés.");
            }
            return message;
        }

        private void authenticate(StompHeaderAccessor accessor) {
            String header = accessor.getFirstNativeHeader("Authorization");
            if (!StringUtils.hasText(header) || !header.startsWith("Bearer ")) {
                throw new AccessDeniedException("Authentification JWT requise.");
            }

            try {
                Claims claims = jwtService.parse(header.substring(7)).getPayload();
                String role = claims.get("role", String.class);
                Role.valueOf(role);
                accessor.setUser(new UsernamePasswordAuthenticationToken(
                        claims.getSubject(), null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
            } catch (JwtException | IllegalArgumentException | NullPointerException ex) {
                throw new AccessDeniedException("Token JWT invalide ou expiré.", ex);
            }
        }
    }
}