package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.DiagnosisStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DiagnosisResponse(
        UUID id,
        UUID orchardId,
        String orchardName,
        String imageType,
        String diseaseName,
        Double confidence,
        int detectionCount,
        int imageWidth,
        int imageHeight,
        DiagnosisStatus status,
        List<DiagnosisDetectionResponse> detections,
        String description,
        List<String> symptoms,
        List<String> recommendations,
        String message,
        double confidenceThreshold,
        Instant createdAt,
        String imageUrl,
        String disclaimer) {
}
