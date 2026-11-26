package oliveconnectBE.service.impl;

import oliveconnectBE.dto.AiAnalysisResponse;
import oliveconnectBE.exception.DiagnosisAiUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Locale;

@Service
public class DiagnosisAiClient {

    private static final Logger logger = LoggerFactory.getLogger(DiagnosisAiClient.class);

    private final RestClient restClient;
    private final DiagnosisAiProcessManager processManager;

    public DiagnosisAiClient(
            DiagnosisAiProcessManager processManager,
            @Value("${app.diagnosis.ai-url:http://127.0.0.1:8000}") String baseUrl) {
        this.processManager = processManager;
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public AiAnalysisResponse analyze(byte[] image, String contentType, String imageType) {
        processManager.awaitReady();
        String extension = contentType.equals(MediaType.IMAGE_PNG_VALUE) ? "png" : "jpg";
        ByteArrayResource file = new ByteArrayResource(image) {
            @Override
            public String getFilename() {
                return "olive-diagnosis." + extension;
            }
        };
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.parseMediaType(contentType));

        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("image", new HttpEntity<>(file, fileHeaders));
        parts.add("image_type", imageType.toLowerCase(Locale.ROOT));

        try {
            AiAnalysisResponse response = restClient.post()
                    .uri("/api/analyze")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(parts)
                    .retrieve()
                    .body(AiAnalysisResponse.class);
            if (response == null || response.predictions() == null) {
                throw new DiagnosisAiUnavailableException(
                        "Le service IA a retourné une réponse invalide.", null);
            }
            return response;
        } catch (RestClientException ex) {
            logger.warn("Échec de l'appel au service de diagnostic IA.", ex);
            throw new DiagnosisAiUnavailableException(
                    "Le service d’analyse IA est indisponible. Réessayez plus tard.", ex);
        }
    }
}
