package oliveconnectBE.exception;

public class InvitationDeliveryException extends RuntimeException {
    public InvitationDeliveryException(Throwable cause) {
        super("Le compte n'a pas pu être créé car l'e-mail d'invitation n'a pas pu être envoyé", cause);
    }
}
