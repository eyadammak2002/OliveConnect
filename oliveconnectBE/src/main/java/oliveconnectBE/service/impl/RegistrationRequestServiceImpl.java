package oliveconnectBE.service.impl;

import oliveconnectBE.dao.RegistrationRequestRepository;
import oliveconnectBE.dao.RegistrationRequestDetailsRepository;
import oliveconnectBE.dao.UserByEmailRepository;
import oliveconnectBE.dto.MessageResponse;
import oliveconnectBE.dto.RegistrationDocumentDownload;
import oliveconnectBE.dto.RegistrationRequestResponse;
import oliveconnectBE.dto.RegistrationRequestSubmission;
import oliveconnectBE.dto.UserInvitationRequest;
import oliveconnectBE.dto.UserResponse;
import oliveconnectBE.entities.RegistrationRequest;
import oliveconnectBE.entities.RegistrationRequestDetails;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.RegistrationRequestStatus;
import oliveconnectBE.exception.DuplicateRegistrationRequestException;
import oliveconnectBE.exception.EmailAlreadyUsedException;
import oliveconnectBE.exception.InvalidRegistrationRequestException;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.RegistrationRequestService;
import oliveconnectBE.service.interfaces.UserService;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RegistrationRequestServiceImpl implements RegistrationRequestService {

    private final RegistrationRequestRepository registrationRequestRepository;
    private final RegistrationRequestDetailsRepository registrationRequestDetailsRepository;
    private final UserByEmailRepository userByEmailRepository;
    private final UserService userService;
    private final RegistrationDocumentStorageService documentStorageService;

    public RegistrationRequestServiceImpl(RegistrationRequestRepository registrationRequestRepository,
                                          RegistrationRequestDetailsRepository registrationRequestDetailsRepository,
                                          UserByEmailRepository userByEmailRepository,
                                          UserService userService,
                                          RegistrationDocumentStorageService documentStorageService) {
        this.registrationRequestRepository = registrationRequestRepository;
        this.registrationRequestDetailsRepository = registrationRequestDetailsRepository;
        this.userByEmailRepository = userByEmailRepository;
        this.userService = userService;
        this.documentStorageService = documentStorageService;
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
        registrationRequestRepository.save(registrationRequest);

        registrationRequestDetailsRepository.save(toDetails(email, request, documentKey));

        return new MessageResponse("Votre demande d'adhésion a été transmise à l'administrateur pour validation.");
    }

    @Override
    public List<RegistrationRequestResponse> findPending() {
        Map<String, RegistrationRequestDetails> detailsByEmail =
                registrationRequestDetailsRepository.findAll().stream()
                        .collect(Collectors.toMap(RegistrationRequestDetails::getEmail, Function.identity()));
        return registrationRequestRepository.findAll().stream()
                .filter(request -> request.getStatus() == RegistrationRequestStatus.PENDING)
                .sorted(Comparator.comparing(RegistrationRequest::getRequestedAt).reversed())
                .map(request -> toResponse(request, detailsByEmail.get(request.getEmail())))
                .toList();
    }

    @Override
    public RegistrationDocumentDownload getSupportingDocument(String email) {
        RegistrationRequestDetails details = registrationRequestDetailsRepository.findById(normalizeEmail(email))
                .orElseThrow(() -> new ResourceNotFoundException("Justificatif introuvable."));
        return documentStorageService.load(details.getSupportingDocumentKey());
    }

    @Override
    public UserResponse approve(String email) {
        RegistrationRequest request = getPendingRequest(email);

        UserResponse invitedUser = userService.invite(
                new UserInvitationRequest(request.getEmail(), request.getFullName(), Role.FARMER));

        request.setStatus(RegistrationRequestStatus.APPROVED);
        registrationRequestRepository.save(request);
        return invitedUser;
    }

    @Override
    public MessageResponse reject(String email) {
        RegistrationRequest request = getPendingRequest(email);
        request.setStatus(RegistrationRequestStatus.REJECTED);
        registrationRequestRepository.save(request);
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

    private RegistrationRequestResponse toResponse(
            RegistrationRequest request,
            RegistrationRequestDetails details) {
        return new RegistrationRequestResponse(
                request.getEmail(),
                request.getFullName(),
                request.getRequestedAt(),
                request.getStatus(),
                details == null ? null : details.getFirstName(),
                details == null ? null : details.getLastName(),
                details == null ? null : details.getPhone(),
                details == null ? null : details.getAgriculturalStatus(),
                details == null ? null : details.getFarmName(),
                details == null ? null : details.getGovernorate(),
                details == null ? null : details.getDelegation(),
                details == null ? null : details.getFarmAddress(),
                details == null ? null : details.getTotalAreaHectares(),
                details == null ? null : details.getOrchardCount(),
                details == null ? null : details.getOliveVarieties(),
                details == null ? null : details.getOliveTreeCount(),
                details != null && details.getSupportingDocumentKey() != null);
    }

    private RegistrationRequestDetails toDetails(
            String email,
            RegistrationRequestSubmission request,
            String documentKey) {
        RegistrationRequestDetails details = new RegistrationRequestDetails();
        details.setEmail(email);
        details.setFirstName(request.firstName().trim());
        details.setLastName(request.lastName().trim());
        details.setPhone(request.phone().trim());
        details.setAgriculturalStatus(request.agriculturalStatus());
        details.setFarmName(request.farmName().trim());
        details.setGovernorate(request.governorate().trim());
        details.setDelegation(request.delegation().trim());
        details.setFarmAddress(request.farmAddress().trim());
        details.setTotalAreaHectares(request.totalAreaHectares());
        details.setOrchardCount(request.orchardCount());
        details.setOliveVarieties(request.oliveVarieties().trim());
        details.setOliveTreeCount(request.oliveTreeCount());
        details.setSupportingDocumentKey(documentKey);
        return details;
    }

    private String fullName(RegistrationRequestSubmission request) {
        return request.firstName().trim() + " " + request.lastName().trim();
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
