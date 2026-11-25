package oliveconnectBE.service.interfaces;

public interface EmailService {
    void sendInvitation(String recipient, String fullName, String invitationUrl);
}
