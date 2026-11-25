package oliveconnectBE.dto;

public record RegistrationDocumentDownload(byte[] content, String contentType, String filename) {
}
