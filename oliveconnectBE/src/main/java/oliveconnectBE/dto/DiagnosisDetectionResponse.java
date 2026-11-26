package oliveconnectBE.dto;

public record DiagnosisDetectionResponse(
        String diseaseName,
        double confidence,
        double x,
        double y,
        double width,
        double height) {
}
