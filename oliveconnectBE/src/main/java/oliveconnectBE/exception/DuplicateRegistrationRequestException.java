package oliveconnectBE.exception;

public class DuplicateRegistrationRequestException extends RuntimeException {
    public DuplicateRegistrationRequestException() {
        super("Une demande d'inscription est déjà en attente pour cette adresse e-mail");
    }
}
