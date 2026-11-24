package oliveconnectBE.exception;

public class InvalidInvitationException extends RuntimeException {
    public InvalidInvitationException() {
        super("Invitation invalide, expirée ou déjà utilisée");
    }
}
