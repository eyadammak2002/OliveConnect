package oliveconnectBE.controller;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import oliveconnectBE.dto.AcceptInvitationRequest;
import oliveconnectBE.dto.AuthResponse;
import oliveconnectBE.dto.LoginRequest;
import oliveconnectBE.dto.MessageResponse;
import oliveconnectBE.dto.RegistrationRequestSubmission;
import oliveconnectBE.dto.UserResponse;
import oliveconnectBE.service.interfaces.AuthService;
import oliveconnectBE.service.interfaces.RegistrationRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final RegistrationRequestService registrationRequestService;

    public AuthController(AuthService authService, RegistrationRequestService registrationRequestService) {
        this.authService = authService;
        this.registrationRequestService = registrationRequestService;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping(value = "/registration-requests", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MessageResponse> requestRegistration(
            @Valid @RequestPart("request") RegistrationRequestSubmission request,
            @RequestPart("supportingDocument") MultipartFile supportingDocument) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(registrationRequestService.submit(request, supportingDocument));
    }

    @PostMapping("/accept-invitation")
    public MessageResponse acceptInvitation(@Valid @RequestBody AcceptInvitationRequest request) {
        return authService.acceptInvitation(request);
    }

    @GetMapping("/me")
    public UserResponse currentUser(Authentication authentication) {
        return authService.currentUser(UUID.fromString(authentication.getName()));
    }

    /** Langue préférée du compte connecté (identité lue dans le jeton). Corps : {@code {"language": "fr" | "en"}}. */
    @org.springframework.web.bind.annotation.PutMapping("/me/language")
    public UserResponse updateLanguage(Authentication authentication,
                                       @RequestBody java.util.Map<String, String> body) {
        return authService.updateLanguage(UUID.fromString(authentication.getName()), body.get("language"));
    }
}
