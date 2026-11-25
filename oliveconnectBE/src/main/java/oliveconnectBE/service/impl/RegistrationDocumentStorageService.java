package oliveconnectBE.service.impl;

import oliveconnectBE.dto.RegistrationDocumentDownload;
import oliveconnectBE.exception.InvalidRegistrationDocumentException;
import oliveconnectBE.exception.RegistrationDocumentStorageException;
import oliveconnectBE.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.UUID;

@Service
public class RegistrationDocumentStorageService {

    private static final Logger logger = LoggerFactory.getLogger(RegistrationDocumentStorageService.class);
    private static final long MAX_DOCUMENT_SIZE = 5L * 1024 * 1024;
    private static final byte[] PNG_SIGNATURE = new byte[] {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
    };

    private final Path storageDirectory;

    public RegistrationDocumentStorageService(
            @Value("${app.registration-documents.directory:./.data/registration-documents}") String directory) {
        this.storageDirectory = Path.of(directory).toAbsolutePath().normalize();
    }

    public String store(MultipartFile document) {
        if (document == null || document.isEmpty()) {
            throw new InvalidRegistrationDocumentException("Le justificatif est obligatoire.");
        }
        if (document.getSize() > MAX_DOCUMENT_SIZE) {
            throw new InvalidRegistrationDocumentException("Le justificatif ne doit pas dépasser 5 Mo.");
        }

        byte[] content;
        try {
            content = document.getBytes();
        } catch (IOException ex) {
            throw new RegistrationDocumentStorageException("Impossible de lire le justificatif.", ex);
        }

        String extension = detectExtension(content);
        String storageKey = UUID.randomUUID() + extension;
        try {
            Files.createDirectories(storageDirectory);
            Files.write(storageDirectory.resolve(storageKey), content, StandardOpenOption.CREATE_NEW);
        } catch (IOException ex) {
            logger.error("Impossible de stocker le justificatif de demande.", ex);
            throw new RegistrationDocumentStorageException("Impossible de stocker le justificatif.", ex);
        }
        return storageKey;
    }

    public RegistrationDocumentDownload load(String storageKey) {
        if (storageKey == null || !storageKey.matches(
                "[0-9a-fA-F-]{36}\\.(pdf|jpg|png)")) {
            throw new ResourceNotFoundException("Justificatif introuvable.");
        }

        Path file = storageDirectory.resolve(storageKey).normalize();
        if (!file.startsWith(storageDirectory) || !Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("Justificatif introuvable.");
        }

        String extension = storageKey.substring(storageKey.lastIndexOf('.') + 1);
        String contentType = switch (extension) {
            case "pdf" -> "application/pdf";
            case "jpg" -> "image/jpeg";
            case "png" -> "image/png";
            default -> throw new ResourceNotFoundException("Justificatif introuvable.");
        };
        try {
            return new RegistrationDocumentDownload(
                    Files.readAllBytes(file),
                    contentType,
                    "justificatif." + extension);
        } catch (IOException ex) {
            logger.error("Impossible de lire le justificatif stocké.", ex);
            throw new RegistrationDocumentStorageException("Impossible de lire le justificatif.", ex);
        }
    }

    private String detectExtension(byte[] content) {
        if (content.length >= 5
                && "%PDF-".equals(new String(content, 0, 5, StandardCharsets.US_ASCII))) {
            return ".pdf";
        }
        if (content.length >= PNG_SIGNATURE.length
                && Arrays.equals(PNG_SIGNATURE, Arrays.copyOf(content, PNG_SIGNATURE.length))) {
            return ".png";
        }
        if (content.length >= 3
                && (content[0] & 0xff) == 0xff
                && (content[1] & 0xff) == 0xd8
                && (content[2] & 0xff) == 0xff) {
            return ".jpg";
        }
        throw new InvalidRegistrationDocumentException("Le justificatif doit être un fichier PDF, JPG ou PNG valide.");
    }
}
