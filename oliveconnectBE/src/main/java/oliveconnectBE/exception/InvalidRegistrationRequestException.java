package oliveconnectBE.exception;

public class InvalidRegistrationRequestException extends RuntimeException {
    public InvalidRegistrationRequestException(String email) {
        super("La demande d'inscription n'est plus en attente : " + email);
    }
}
