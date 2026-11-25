package oliveconnectBE.exception;

public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException() {
        super("Identifiants invalides ou compte non activé");
    }
}
