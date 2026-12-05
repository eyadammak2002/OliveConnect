package oliveconnectBE.service.impl;

import oliveconnectBE.dao.UserByEmailRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dao.InvitationTokenRepository;
import oliveconnectBE.dto.*;
import oliveconnectBE.entities.InvitationToken;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.UserByEmail;
import oliveconnectBE.exception.EmailAlreadyUsedException;
import oliveconnectBE.exception.InvitationDeliveryException;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.mapper.UserMapper;
import oliveconnectBE.service.interfaces.EmailService;
import oliveconnectBE.service.interfaces.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class UserServiceImpl implements UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserServiceImpl.class);

    private final UserRepository userRepository;
    private final UserByEmailRepository userByEmailRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper mapper;
    private final InvitationTokenRepository invitationTokenRepository;
    private final EmailService emailService;
    private final SecureRandom secureRandom = new SecureRandom();
    private final String appBaseUrl;
    private final oliveconnectBE.events.AccountEventTracker accountEvents;

    public UserServiceImpl(UserRepository userRepository,
                           UserByEmailRepository userByEmailRepository,
                           PasswordEncoder passwordEncoder,
                           UserMapper mapper,
                           InvitationTokenRepository invitationTokenRepository,
                           EmailService emailService,
                           @Value("${app.base-url}") String appBaseUrl,
                           oliveconnectBE.events.AccountEventTracker accountEvents) {
        this.accountEvents = accountEvents;
        this.userRepository = userRepository;
        this.userByEmailRepository = userByEmailRepository;
        this.passwordEncoder = passwordEncoder;
        this.mapper = mapper;
        this.invitationTokenRepository = invitationTokenRepository;
        this.emailService = emailService;
        this.appBaseUrl = appBaseUrl.replaceAll("/+$", "");
    }

    @Override
    public UserResponse create(UserCreateRequest req) {
        String email = req.email().trim().toLowerCase();
        if (userByEmailRepository.existsById(email)) {
            throw new EmailAlreadyUsedException(email);
        }
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(req.fullName());
        user.setRole(req.role().name());
        user.setCreatedAt(Instant.now());
        user.setEnabled(true);

        userRepository.save(user);
        userByEmailRepository.save(new UserByEmail(email, user.getId()));
        accountEvents.accountCreated(user, false);
        return mapper.toResponse(user);
    }

    @Override
    public UserResponse invite(UserInvitationRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userByEmailRepository.existsById(email)) {
            throw new EmailAlreadyUsedException(email);
        }

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setRole(request.role().name());
        user.setCreatedAt(Instant.now());
        user.setEnabled(false);

        String token = newInvitationToken();
        InvitationToken invitation = new InvitationToken();
        invitation.setTokenHash(hashToken(token));
        invitation.setUserId(user.getId());
        invitation.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        invitation.setUsed(false);

        userRepository.save(user);
        userByEmailRepository.save(new UserByEmail(email, user.getId()));
        invitationTokenRepository.save(invitation);
        try {
            emailService.sendInvitation(email, user.getFullName(),
                    appBaseUrl + "/accept-invitation?token=" + token);
        } catch (MailException ex) {
            invitationTokenRepository.deleteById(invitation.getTokenHash());
            userByEmailRepository.deleteById(email);
            userRepository.deleteById(user.getId());
            logger.error("Échec de l'envoi SMTP de l'invitation; le compte provisoire a été supprimé.", ex);
            throw new InvitationDeliveryException(ex);
        }
        accountEvents.accountCreated(user, true);
        return mapper.toResponse(user);
    }

    @Override
    public List<UserResponse> findAll() {
        return userRepository.findAll().stream().map(mapper::toResponse).toList();
    }

    @Override
    public UserResponse findById(UUID id) {
        return mapper.toResponse(getOrThrow(id));
    }

    @Override
    public UserResponse update(UUID id, UserUpdateRequest req) {
        User user = getOrThrow(id);
        User before = new User();
        before.setId(user.getId());
        before.setFullName(user.getFullName());
        before.setRole(user.getRole());
        user.setFullName(req.fullName());
        user.setRole(req.role().name());
        User saved = userRepository.save(user);
        accountEvents.accountUpdated(before, saved);
        return mapper.toResponse(saved);
    }

    @Override
    public void delete(UUID id) {
        User user = getOrThrow(id);
        userByEmailRepository.deleteById(user.getEmail());
        userRepository.deleteById(id);
        accountEvents.accountDeleted(user);
    }

    private User getOrThrow(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable : " + id));
    }

    private String newInvitationToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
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
}