package oliveconnectBE.controller;

import oliveconnectBE.dto.UserResponse;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.service.interfaces.AuthService;
import oliveconnectBE.service.interfaces.UserStatsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserStatsControllerTest {

    @Mock private UserStatsService statsService;
    @Mock private AuthService authService;
    @InjectMocks private UserStatsController controller;

    @Test
    void usesCurrentProfileRoleInsteadOfStaleTokenRole() {
        UUID userId = UUID.randomUUID();
        var authentication = new UsernamePasswordAuthenticationToken(
                userId.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_FARMER")));
        when(authService.currentUser(userId)).thenReturn(
                new UserResponse(userId, "admin@example.test", "Admin", "ADMIN", null, true, "fr"));

        controller.myStats(authentication, "season", null, null, null, null);

        verify(statsService).stats(userId, oliveconnectBE.entities.enums.Role.ADMIN,
                "season", null, null, null, null);
    }

    @Test
    void servesAllPeriodsForAdministratorCollectionManagerAndMillManagerProfiles() {
        List<Role> roles = List.of(Role.ADMIN, Role.COLLECTION_MANAGER, Role.MILL_MANAGER);
        List<String> periods = List.of("week", "month", "season", "year", "custom");

        for (Role role : roles) {
            UUID userId = UUID.randomUUID();
            var authentication = new UsernamePasswordAuthenticationToken(
                    userId.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_FARMER")));
            when(authService.currentUser(userId)).thenReturn(
                    new UserResponse(userId, role.name().toLowerCase() + "@example.test", role.name(), role.name(),
                            null, true, "fr"));

            for (String period : periods) {
                String from = period.equals("custom") ? "2026-11-01" : null;
                String to = period.equals("custom") ? "2026-11-30" : null;

                controller.myStats(authentication, period, from, to, null, null);

                verify(statsService).stats(userId, role, period, from, to, null, null);
            }
        }
    }
}
