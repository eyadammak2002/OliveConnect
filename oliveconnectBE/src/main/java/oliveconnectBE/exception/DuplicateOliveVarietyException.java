package oliveconnectBE.exception;

public class DuplicateOliveVarietyException extends RuntimeException {
    public DuplicateOliveVarietyException(String label) {
        super("Une variété nommée « " + label + " » existe déjà.");
    }
}
