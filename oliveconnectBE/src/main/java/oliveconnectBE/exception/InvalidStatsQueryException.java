package oliveconnectBE.exception;

/** Paramètres de période invalides pour les statistiques (réponse 422). */
public class InvalidStatsQueryException extends RuntimeException {

    public InvalidStatsQueryException(String message) {
        super(message);
    }
}
