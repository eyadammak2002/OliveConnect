package oliveconnectBE.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, String>> notFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(EmailAlreadyUsedException.class)
    public ResponseEntity<Map<String, String>> conflict(EmailAlreadyUsedException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(DuplicateOliveVarietyException.class)
    public ResponseEntity<Map<String, String>> duplicateOliveVariety(DuplicateOliveVarietyException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(InvalidOliveVarietyException.class)
    public ResponseEntity<Map<String, String>> invalidOliveVariety(InvalidOliveVarietyException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(InvalidDiagnosisImageException.class)
    public ResponseEntity<Map<String, String>> invalidDiagnosisImage(InvalidDiagnosisImageException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(DiagnosisAiUnavailableException.class)
    public ResponseEntity<Map<String, String>> diagnosisAiUnavailable(DiagnosisAiUnavailableException ex) {
        logger.warn("Le service IA de diagnostic n’est pas disponible.", ex);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(DiagnosisImageStorageException.class)
    public ResponseEntity<Map<String, String>> diagnosisImageStorage(DiagnosisImageStorageException ex) {
        logger.error("Erreur de stockage d'une image de diagnostic.", ex);
        return ResponseEntity.internalServerError()
                .body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(HarvestRequestNotEditableException.class)
    public ResponseEntity<Map<String, String>> harvestRequestNotEditable(HarvestRequestNotEditableException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(InvalidStatsQueryException.class)
    public ResponseEntity<Map<String, String>> invalidStatsQuery(InvalidStatsQueryException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> illegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler({DuplicateRegistrationRequestException.class, InvalidRegistrationRequestException.class})
    public ResponseEntity<Map<String, String>> registrationRequestConflict(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> unauthorized(InvalidCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(InvalidInvitationException.class)
    public ResponseEntity<Map<String, String>> invalidInvitation(InvalidInvitationException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(InvalidRegistrationDocumentException.class)
    public ResponseEntity<Map<String, String>> invalidRegistrationDocument(InvalidRegistrationDocumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(RegistrationDocumentStorageException.class)
    public ResponseEntity<Map<String, String>> registrationDocumentStorage(RegistrationDocumentStorageException ex) {
        logger.error("Erreur de stockage d'un justificatif d'inscription.", ex);
        return ResponseEntity.internalServerError()
                .body(Map.of("error", "Impossible de traiter le justificatif."));
    }

    @ExceptionHandler(InvitationDeliveryException.class)
    public ResponseEntity<Map<String, String>> invitationDelivery(InvitationDeliveryException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException ex) {
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(f -> f.getField(),
                        f -> f.getDefaultMessage() == null ? "invalide" : f.getDefaultMessage(),
                        (a, b) -> a));
        return ResponseEntity.badRequest().body(errors);
    }
}