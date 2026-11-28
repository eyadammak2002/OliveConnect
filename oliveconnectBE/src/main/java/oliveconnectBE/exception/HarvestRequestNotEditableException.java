package oliveconnectBE.exception;

public class HarvestRequestNotEditableException extends RuntimeException {
    public HarvestRequestNotEditableException() {
        super("Cette demande ne peut plus être modifiée ou annulée.");
    }

    public HarvestRequestNotEditableException(String message) {
        super(message);
    }
}
