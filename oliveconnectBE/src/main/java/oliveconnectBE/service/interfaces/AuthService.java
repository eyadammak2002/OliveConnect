package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.AcceptInvitationRequest;
import oliveconnectBE.dto.AuthResponse;
import oliveconnectBE.dto.LoginRequest;
import oliveconnectBE.dto.MessageResponse;
import oliveconnectBE.dto.UserResponse;

import java.util.UUID;

public interface AuthService {
    AuthResponse login(LoginRequest request);
    MessageResponse acceptInvitation(AcceptInvitationRequest request);
    UserResponse currentUser(UUID userId);

    /** Enregistre la langue préférée (fr / en) du compte authentifié. */
    UserResponse updateLanguage(UUID userId, String language);
}
