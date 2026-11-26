package oliveconnectBE.service.impl;

import oliveconnectBE.exception.DiagnosisImageStorageException;
import oliveconnectBE.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

@Service
public class DiagnosisImageStorageService {

    private static final Logger logger = LoggerFactory.getLogger(DiagnosisImageStorageService.class);
    private final Path storageDirectory;

    public DiagnosisImageStorageService(
            @Value("${app.diagnosis.image-directory:./.data/diagnoses}") String directory) {
        this.storageDirectory = Path.of(directory).toAbsolutePath().normalize();
    }

    public String store(byte[] image, String contentType) {
        String extension = contentType.equals(MediaType.IMAGE_PNG_VALUE) ? ".png" : ".jpg";
        String key = UUID.randomUUID() + extension;
        try {
            Files.createDirectories(storageDirectory);
            Files.write(storageDirectory.resolve(key), image, StandardOpenOption.CREATE_NEW);
            return key;
        } catch (IOException ex) {
            logger.error("Impossible de stocker l'image d'un diagnostic.", ex);
            throw new DiagnosisImageStorageException("Impossible de stocker l'image du diagnostic.", ex);
        }
    }

    public byte[] load(String key) {
        Path file = resolve(key);
        try {
            return Files.readAllBytes(file);
        } catch (IOException ex) {
            logger.error("Impossible de lire l'image d'un diagnostic.", ex);
            throw new DiagnosisImageStorageException("Impossible de lire l'image du diagnostic.", ex);
        }
    }

    public void delete(String key) {
        Path file = resolve(key);
        try {
            Files.delete(file);
        } catch (IOException ex) {
            logger.error("Impossible de supprimer l'image d'un diagnostic.", ex);
            throw new DiagnosisImageStorageException("Impossible de supprimer l'image du diagnostic.", ex);
        }
    }

    private Path resolve(String key) {
        if (key == null || !key.matches("[0-9a-fA-F-]{36}\\.(jpg|png)")) {
            throw new ResourceNotFoundException("Image de diagnostic introuvable.");
        }
        Path file = storageDirectory.resolve(key).normalize();
        if (!file.startsWith(storageDirectory) || !Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("Image de diagnostic introuvable.");
        }
        return file;
    }
}
