package oliveconnectBE.exception;

public class InvalidOliveVarietyException extends RuntimeException {
    public InvalidOliveVarietyException() {
        super("Une variété sélectionnée est introuvable ou inactive.");
    }
}
