package oliveconnectBE.service.impl;

import oliveconnectBE.dao.RegistrationRequestRepository;
import oliveconnectBE.dao.UserByEmailRepository;
import oliveconnectBE.dto.MessageResponse;
import oliveconnectBE.dto.RegistrationDocumentDownload;
import oliveconnectBE.dto.RegistrationRequestResponse;
import oliveconnectBE.dto.RegistrationRequestSubmission;
import oliveconnectBE.dto.UserInvitationRequest;
import oliveconnectBE.dto.UserResponse;
import oliveconnectBE.entities.RegistrationRequest;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.RegistrationRequestStatus;
import oliveconnectBE.exception.DuplicateRegistrationRequestException;
import oliveconnectBE.exception.EmailAlreadyUsedException;
import oliveconnectBE.exception.InvalidRegistrationRequestException;
import oliveconnectBE.monitoring.OliveConnectBusinessMetrics;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.RegistrationRequestService;
import oliveconnectBE.service.interfaces.UserService;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class RegistrationRequestServiceImpl implements RegistrationRequestService {

    private final RegistrationRequestRepository registrationRequestRepository;
    private final UserByEmailRepository userByEmailRepository;
    private final UserService userService;
    private final RegistrationDocumentStorageService documentStorageService;
    private final NotificationService notificationService;

    private final oliveconnectBE.events.AccountEventTracker accountEvents;
    private final OliveConnectBusinessMetrics businessMetrics;

    public RegistrationRequestServiceImpl(RegistrationRequestRepository registrationRequestRepository,
                                          UserByEmailRepository userByEmailRepository,
                                          UserService userService,
                                          RegistrationDocumentStorageService documentStorageService,
                                          NotificationService notificationService,
                                          oliveconnectBE.events.AccountEventTracker accountEvents,
                                          OliveConnectBusinessMetrics businessMetrics) {
        this.accountEvents = accountEvents;
        this.businessMetrics = businessMetrics;
        this.registrationRequestRepository = registrationRequestRepository;
        this.userByEmailRepository = userByEmailRepository;
        this.userService = userService;
        this.documentStorageService = documentStorageService;
        this.notificationService = notificationService;
    }

    @Override
    public MessageResponse submit(RegistrationRequestSubmission request, MultipartFile supportingDocument) {
        String email = normalizeEmail(request.email());
        if (userByEmailRepository.existsById(email)) {
            throw new EmailAlreadyUsedException(email);
        }

        RegistrationRequest existing = registrationRequestRepository.findById(email).orElse(null);
        if (existing != null && existing.getStatus() == RegistrationRequestStatus.PENDING) {
            throw new DuplicateRegistrationRequestException();
        }

        String documentKey = documentStorageService.store(supportingDocument);
        RegistrationRequest registrationRequest = existing == null
                ? new RegistrationRequest()
                : existing;
        registrationRequest.setEmail(email);
        registrationRequest.setFullName(fullName(request));
        registrationRequest.setRequestedAt(Instant.now());
        registrationRequest.setStatus(RegistrationRequestStatus.PENDING);
        applyDetails(registrationRequest, request, documentKey);
        registrationRequestRepository.save(registrationRequest);
        businessMetrics.registrationSubmitted();
        // La demande est identifiée par l'e-mail (clé primaire) : pas d'UUID à référencer.
        notificationService.notifyRole(Role.ADMIN, "Nouvelle demande d'inscription",
                "Nouvelle demande d'inscription reçue de " + registrationRequest.getFullName()
                        + (registrationRequest.getFarmName() != null ? " (" + registrationRequest.getFarmName() + ")" : "")
                        + ".",
                "REGISTRATION_REQUEST", null);

        return new MessageResponse("Votre demande d'adhésion a été transmise à l'administrateur pour validation.");
    }

    @Override
    public List<RegistrationRequestResponse> findPending() {
        return registrationRequestRepository.findAll().stream()
                .filter(request -> request.getStatus() == RegistrationRequestStatus.PENDING)
                .sorted(Comparator.comparing(RegistrationRequest::getRequestedAt).reversed())
                .map(this::toResponse)
                .toList();
    }

    @Override
    public RegistrationDocumentDownload getSupportingDocument(String email) {
        RegistrationRequest request = registrationRequestRepository.findById(normalizeEmail(email))
                .filter(found -> found.getSupportingDocumentKey() != null)
                .orElseThrow(() -> new ResourceNotFoundException("Justificatif introuvable."));
        return documentStorageService.load(request.getSupportingDocumentKey());
    }

    @Override
    public UserResponse approve(String email) {
        RegistrationRequest request = getPendingRequest(email);

        UserResponse invitedUser = userService.invite(
                new UserInvitationRequest(request.getEmail(), request.getFullName(), Role.FARMER));

        request.setStatus(RegistrationRequestStatus.APPROVED);
        registrationRequestRepository.save(request);
        accountEvents.registrationDecided(request.getFullName(), true, invitedUser.id());
        return invitedUser;
    }

    @Override
    public MessageResponse reject(String email) {
        RegistrationRequest request = getPendingRequest(email);
        request.setStatus(RegistrationRequestStatus.REJECTED);
        registrationRequestRepository.save(request);
        accountEvents.registrationDecided(request.getFullName(), false, null);
        return new MessageResponse("La demande d'inscription a été refusée.");
    }

    private RegistrationRequest getPendingRequest(String email) {
        String normalizedEmail = normalizeEmail(email);
        RegistrationRequest request = registrationRequestRepository.findById(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Demande d'inscription introuvable"));
        if (request.getStatus() != RegistrationRequestStatus.PENDING) {
            throw new InvalidRegistrationRequestException(normalizedEmail);
        }
        return request;
    }

    private RegistrationRequestResponse toResponse(RegistrationRequest request) {
        return new RegistrationRequestResponse(
                request.getEmail(),
                request.getFullName(),
                request.getRequestedAt(),
                request.getStatus(),
                request.getFirstName(),
                request.getLastName(),
                request.getPhone(),
                request.getAgriculturalStatus(),
                request.getFarmName(),
                request.getGovernorate(),
                request.getDelegation(),
                request.getFarmAddress(),
                request.getTotalAreaHectares(),
                request.getOrchardCount(),
                request.getOliveVarieties(),
                request.getOliveTreeCount(),
                request.getSupportingDocumentKey() != null);
    }

    private void applyDetails(
            RegistrationRequest target,
            RegistrationRequestSubmission request,
            String documentKey) {
        target.setFirstName(request.firstName().trim());
        target.setLastName(request.lastName().trim());
        target.setPhone(request.phone().trim());
        target.setAgriculturalStatus(request.agriculturalStatus());
        target.setFarmName(request.farmName().trim());
        target.setGovernorate(request.governorate().trim());
        target.setDelegation(request.delegation().trim());
        target.setFarmAddress(request.farmAddress().trim());
        target.setTotalAreaHectares(request.totalAreaHectares());
        target.setOrchardCount(request.orchardCount());
        target.setOliveVarieties(request.oliveVarieties().trim());
        target.setOliveTreeCount(request.oliveTreeCount());
        target.setSupportingDocumentKey(documentKey);
    }

    private String fullName(RegistrationRequestSubmission request) {
        return request.firstName().trim() + " " + request.lastName().trim();
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
