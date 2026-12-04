package oliveconnectBE.service.impl;

import oliveconnectBE.dao.InvitationTokenRepository;
import oliveconnectBE.dao.UserByEmailRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.AcceptInvitationRequest;
import oliveconnectBE.dto.AuthResponse;
import oliveconnectBE.dto.AuthUserResponse;
import oliveconnectBE.dto.LoginRequest;
import oliveconnectBE.dto.MessageResponse;
import oliveconnectBE.dto.UserResponse;
import oliveconnectBE.entities.InvitationToken;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.exception.InvalidCredentialsException;
import oliveconnectBE.exception.InvalidInvitationException;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.monitoring.OliveConnectBusinessMetrics;
import oliveconnectBE.security.JwtService;
import oliveconnectBE.service.interfaces.AuthService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final UserByEmailRepository userByEmailRepository;
    private final InvitationTokenRepository invitationTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final OliveConnectBusinessMetrics businessMetrics;

    private final oliveconnectBE.events.AccountEventTracker accountEvents;
    static final java.util.Set<String> SUPPORTED_LANGUAGES = java.util.Set.of("fr", "en");

    public AuthServiceImpl(UserRepository userRepository,
                           UserByEmailRepository userByEmailRepository,
                           InvitationTokenRepository invitationTokenRepository,
                           PasswordEncoder passwordEncoder,
                           JwtService jwtService,
                           oliveconnectBE.events.AccountEventTracker accountEvents,
                           OliveConnectBusinessMetrics businessMetrics) {
        this.accountEvents = accountEvents;
        this.businessMetrics = businessMetrics;
        this.userRepository = userRepository;
        this.userByEmailRepository = userByEmailRepository;
        this.invitationTokenRepository = invitationTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = userByEmailRepository.findById(email)
                .flatMap(index -> userRepository.findById(index.getUserId()))
                .orElseThrow(() -> {
                    businessMetrics.loginFailed();
                    return new InvalidCredentialsException();
                });
        Role role = supportedRole(user.getRole());
        if (!user.isEnabled() || user.getPasswordHash() == null
                || role == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            businessMetrics.loginFailed();
            throw new InvalidCredentialsException();
        }
        accountEvents.login(user);
        String token = jwtService.generateToken(user, role);
        businessMetrics.loginSucceeded();
        return new AuthResponse(token,
                new AuthUserResponse(user.getId(), user.getEmail(), user.getFullName(), role, user.getPreferredLanguage()));
    }

    @Override
    public MessageResponse acceptInvitation(AcceptInvitationRequest request) {
        String tokenHash = hashToken(request.token());
        InvitationToken invitation = invitationTokenRepository.findById(tokenHash)
                .orElseThrow(InvalidInvitationException::new);
        if (!constantTimeEquals(tokenHash, invitation.getTokenHash())
                || invitation.isUsed()
                || !invitation.getExpiresAt().isAfter(Instant.now())) {
            throw new InvalidInvitationException();
        }

        User user = userRepository.findById(invitation.getUserId())
                .orElseThrow(InvalidInvitationException::new);
        if (user.isEnabled() || !invitationTokenRepository.markAsUsedIfUnused(tokenHash)) {
            throw new InvalidInvitationException();
        }

        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setEnabled(true);
        userRepository.save(user);
        accountEvents.accountActivated(user);
        return new MessageResponse("Compte activé avec succès");
    }

    @Override
    public UserResponse updateLanguage(UUID userId, String language) {
        String value = language == null ? "" : language.trim().toLowerCase(java.util.Locale.ROOT);
        if (!SUPPORTED_LANGUAGES.contains(value)) {
            throw new IllegalArgumentException("Langue non prise en charge : utilisez fr ou en.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));
        user.setPreferredLanguage(value);
        userRepository.save(user);
        return currentUser(userId);
    }

    @Override
    public UserResponse currentUser(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));
        if (!user.isEnabled()) {
            throw new InvalidCredentialsException();
        }
        Role role = supportedRole(user.getRole());
        if (role == null) {
            throw new InvalidCredentialsException();
        }
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), role.name(), user.getCreatedAt(), user.isEnabled(),
                user.getPreferredLanguage());
    }

    private Role supportedRole(String role) {
        if (role == null) {
            return null;
        }
        try {
            return Role.valueOf(role);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponible", ex);
        }
    }

    private boolean constantTimeEquals(String first, String second) {
        return MessageDigest.isEqual(first.getBytes(StandardCharsets.US_ASCII),
                second.getBytes(StandardCharsets.US_ASCII));
    }
}
