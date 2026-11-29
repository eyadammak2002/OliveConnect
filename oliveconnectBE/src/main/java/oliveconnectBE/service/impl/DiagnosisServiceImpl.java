package oliveconnectBE.service.impl;

import oliveconnectBE.events.BusinessEventTracker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import oliveconnectBE.dao.DiagnosisRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dto.AiAnalysisResponse;
import oliveconnectBE.dto.AiDetection;
import oliveconnectBE.dto.DiagnosisDetectionResponse;
import oliveconnectBE.dto.DiagnosisImageType;
import oliveconnectBE.dto.DiagnosisPageResponse;
import oliveconnectBE.dto.DiagnosisResponse;
import oliveconnectBE.entities.Diagnosis;
import oliveconnectBE.entities.DiagnosisKey;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.udt.AlertSummary;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.enums.DiagnosisStatus;
import oliveconnectBE.exception.DiagnosisAiUnavailableException;
import oliveconnectBE.exception.InvalidDiagnosisImageException;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.DiagnosisService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class DiagnosisServiceImpl implements DiagnosisService {

    private static final Logger logger = LoggerFactory.getLogger(DiagnosisServiceImpl.class);
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
    };
    private static final String DISCLAIMER =
            "Ce résultat est une prédiction automatisée et ne constitue pas un diagnostic agronomique certain. "
                    + "Faites confirmer toute suspicion par un spécialiste.";

    private static final int RECENT_ALERTS_LIMIT = 5;

    private final DiagnosisRepository diagnosisRepository;
    private final OrchardRepository orchardRepository;
    private final DiagnosisAiClient aiClient;
    private final DiagnosisImageStorageService imageStorage;
    private final BusinessEventTracker tracker;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final long maxImageBytes;
    private final double confidenceThreshold;

    public DiagnosisServiceImpl(
            DiagnosisRepository diagnosisRepository,
            OrchardRepository orchardRepository,
            DiagnosisAiClient aiClient,
            DiagnosisImageStorageService imageStorage,
            BusinessEventTracker tracker,
            @Value("${app.diagnosis.max-image-size:5MB}") String maxImageSize,
            @Value("${app.diagnosis.confidence-threshold:0.65}") double confidenceThreshold) {
        this.diagnosisRepository = diagnosisRepository;
        this.orchardRepository = orchardRepository;
        this.aiClient = aiClient;
        this.imageStorage = imageStorage;
        this.tracker = tracker;
        this.maxImageBytes = DataSize.parse(maxImageSize).toBytes();
        if (confidenceThreshold < 0 || confidenceThreshold > 1) {
            throw new IllegalArgumentException("Le seuil de confiance doit être compris entre 0 et 1.");
        }
        this.confidenceThreshold = confidenceThreshold;
    }

    @Override
    public DiagnosisResponse analyze(
            UUID farmerId, UUID orchardId, DiagnosisImageType imageType, MultipartFile image) {
        Orchard orchard = getOwnedOrchard(farmerId, orchardId);
        byte[] content = validateAndReadImage(image);
        String contentType = detectContentType(content);

        AiAnalysisResponse aiResponse = aiClient.analyze(content, contentType, imageType.name());
        if (aiResponse.imageWidth() < 1 || aiResponse.imageHeight() < 1) {
            throw new DiagnosisAiUnavailableException(
                    "Le service IA a retourné des dimensions d’image invalides.", null);
        }
        List<DiagnosisDetectionResponse> detections = validatePredictions(aiResponse);
        DiagnosisDetectionResponse topDetection = detections.stream()
                .max(Comparator.comparingDouble(DiagnosisDetectionResponse::confidence))
                .orElse(null);
        DiagnosisStatus status = determineStatus(topDetection);
        String imageKey = imageStorage.store(content, contentType);

        Diagnosis diagnosis = new Diagnosis();
        diagnosis.setKey(new DiagnosisKey(farmerId, UUID.randomUUID()));
        diagnosis.setOrchardId(orchardId);
        diagnosis.setOrchardName(orchard.getName());
        diagnosis.setImageType(imageType.name());
        diagnosis.setImageKey(imageKey);
        diagnosis.setDiseaseName(topDetection == null ? null : topDetection.diseaseName());
        diagnosis.setConfidence(topDetection == null ? null : topDetection.confidence());
        diagnosis.setDetectionCount(detections.size());
        diagnosis.setImageWidth(aiResponse.imageWidth());
        diagnosis.setImageHeight(aiResponse.imageHeight());
        diagnosis.setStatus(status.name());
        diagnosis.setPredictionsJson(writePredictions(detections));
        diagnosis.setCreatedAt(Instant.now());
        try {
            diagnosis = diagnosisRepository.save(diagnosis);
        } catch (RuntimeException ex) {
            try {
                imageStorage.delete(imageKey);
            } catch (RuntimeException cleanupException) {
                logger.error("Impossible de nettoyer l'image après l'échec de l'enregistrement.", cleanupException);
            }
            throw ex;
        }
        DiagnosisResponse response = toResponse(diagnosis);
        recordRecentAlert(orchard, diagnosis, status, response.message());
        if (status == DiagnosisStatus.DETECTED) {
            // Alerte terrain : historisée sur le verger et notifiée au responsable de collecte (ORCHARD_ALERT).
            tracker.orchardAlert(orchard, diagnosis.getKey().getId(), diagnosis.getDiseaseName(), diagnosis.getConfidence());
        }
        return response;
    }

    /**
     * Motif Subset : le verger conserve uniquement les {@value #RECENT_ALERTS_LIMIT} derniers diagnostics,
     * l'historique complet restant dans la table diagnoses.
     */
    private void recordRecentAlert(Orchard orchard, Diagnosis diagnosis, DiagnosisStatus status, String description) {
        AlertSummary alert = AlertSummary.builder()
                .diagnosisId(diagnosis.getKey().getId())
                .alertType(diagnosis.getDiseaseName() != null ? diagnosis.getDiseaseName() : status.name())
                .description(description)
                .createdAt(diagnosis.getCreatedAt())
                .status(status)
                .build();
        List<AlertSummary> alerts = new ArrayList<>();
        alerts.add(alert);
        if (orchard.getRecentAlerts() != null) {
            orchard.getRecentAlerts().stream()
                    .filter(existing -> !alert.getDiagnosisId().equals(existing.getDiagnosisId()))
                    .limit(RECENT_ALERTS_LIMIT - 1L)
                    .forEach(alerts::add);
        }
        orchard.setRecentAlerts(alerts);
        try {
            orchardRepository.save(orchard);
        } catch (RuntimeException ex) {
            // Le diagnostic est déjà enregistré : l'échec du résumé ne doit pas faire échouer l'analyse.
            logger.warn("Impossible de mettre à jour les alertes récentes du verger {}.", orchard.getKey().getId(), ex);
        }
    }

    @Override
    public DiagnosisPageResponse findMine(
            UUID farmerId, UUID orchardId, String disease, LocalDate fromDate, LocalDate toDate, int page, int size) {
        if (orchardId != null) {
            getOwnedOrchard(farmerId, orchardId);
        }
        return findPage(farmerId, orchardId, disease, fromDate, toDate, page, size);
    }

    @Override
    public DiagnosisPageResponse findForOrchard(
            UUID farmerId, UUID orchardId, String disease, LocalDate fromDate, LocalDate toDate, int page, int size) {
        getOwnedOrchard(farmerId, orchardId);
        return findPage(farmerId, orchardId, disease, fromDate, toDate, page, size);
    }

    @Override
    public DiagnosisResponse findOne(UUID farmerId, UUID diagnosisId) {
        return toResponse(getOwnedDiagnosis(farmerId, diagnosisId));
    }

    @Override
    public byte[] loadImage(UUID farmerId, UUID diagnosisId) {
        return imageStorage.load(getOwnedDiagnosis(farmerId, diagnosisId).getImageKey());
    }

    @Override
    public void delete(UUID farmerId, UUID diagnosisId) {
        Diagnosis diagnosis = getOwnedDiagnosis(farmerId, diagnosisId);
        imageStorage.delete(diagnosis.getImageKey());
        diagnosisRepository.delete(diagnosis);
        orchardRepository.findById(new OrchardKey(farmerId, diagnosis.getOrchardId()))
                .filter(orchard -> orchard.getRecentAlerts() != null)
                .ifPresent(orchard -> {
                    List<AlertSummary> alerts = new ArrayList<>(orchard.getRecentAlerts());
                    if (alerts.removeIf(alert -> diagnosisId.equals(alert.getDiagnosisId()))) {
                        orchard.setRecentAlerts(alerts);
                        orchardRepository.save(orchard);
                    }
                });
    }

    private DiagnosisPageResponse findPage(
            UUID farmerId, UUID orchardId, String disease, LocalDate fromDate, LocalDate toDate, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new IllegalArgumentException("La page doit être positive et la taille comprise entre 1 et 50.");
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin.");
        }
        Instant from = fromDate == null ? null : fromDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant until = toDate == null ? null : toDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        String query = disease == null ? "" : disease.trim().toLowerCase(Locale.ROOT);

        List<Diagnosis> filtered = diagnosisRepository.findByFarmerId(farmerId).stream()
                .filter(diagnosis -> orchardId == null || orchardId.equals(diagnosis.getOrchardId()))
                .filter(diagnosis -> query.isEmpty()
                        || diagnosis.getDiseaseName() != null
                        && diagnosis.getDiseaseName().toLowerCase(Locale.ROOT).contains(query))
                .filter(diagnosis -> from == null || !diagnosis.getCreatedAt().isBefore(from))
                .filter(diagnosis -> until == null || diagnosis.getCreatedAt().isBefore(until))
                .sorted(Comparator.comparing(Diagnosis::getCreatedAt).reversed())
                .toList();

        long offset = (long) page * size;
        List<DiagnosisResponse> items = filtered.stream()
                .skip(offset)
                .limit(size)
                .map(this::toResponse)
                .toList();
        int totalPages = (int) Math.ceil((double) filtered.size() / size);
        return new DiagnosisPageResponse(items, page, size, filtered.size(), totalPages);
    }

    private Orchard getOwnedOrchard(UUID farmerId, UUID orchardId) {
        return orchardRepository.findById(new OrchardKey(farmerId, orchardId))
                .orElseThrow(() -> new ResourceNotFoundException("Exploitation ou verger introuvable."));
    }

    private Diagnosis getOwnedDiagnosis(UUID farmerId, UUID diagnosisId) {
        return diagnosisRepository.findById(new DiagnosisKey(farmerId, diagnosisId))
                .orElseThrow(() -> new ResourceNotFoundException("Diagnostic introuvable."));
    }

    private byte[] validateAndReadImage(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new InvalidDiagnosisImageException("Sélectionnez une image JPG, JPEG ou PNG.");
        }
        if (image.getSize() > maxImageBytes) {
            throw new InvalidDiagnosisImageException("L’image dépasse la taille maximale autorisée.");
        }
        try {
            byte[] content = image.getBytes();
            detectContentType(content);
            return content;
        } catch (IOException ex) {
            throw new InvalidDiagnosisImageException("Impossible de lire l’image téléversée.");
        }
    }

    private String detectContentType(byte[] content) {
        if (content.length >= PNG_SIGNATURE.length
                && java.util.Arrays.equals(PNG_SIGNATURE,
                java.util.Arrays.copyOf(content, PNG_SIGNATURE.length))) {
            return MediaType.IMAGE_PNG_VALUE;
        }
        if (content.length >= 3
                && (content[0] & 0xff) == 0xff
                && (content[1] & 0xff) == 0xd8
                && (content[2] & 0xff) == 0xff) {
            return MediaType.IMAGE_JPEG_VALUE;
        }
        throw new InvalidDiagnosisImageException("Le contenu doit être une image JPG, JPEG ou PNG valide.");
    }

    private List<DiagnosisDetectionResponse> validatePredictions(AiAnalysisResponse response) {
        return response.predictions().stream().map(prediction -> {
            if (prediction.className() == null || prediction.className().isBlank()
                    || !Double.isFinite(prediction.confidence())
                    || prediction.confidence() < 0 || prediction.confidence() > 1
                    || !Double.isFinite(prediction.x()) || !Double.isFinite(prediction.y())
                    || !Double.isFinite(prediction.width()) || !Double.isFinite(prediction.height())
                    || prediction.width() < 0 || prediction.height() < 0) {
                throw new DiagnosisAiUnavailableException(
                        "Le service IA a retourné une prédiction invalide.", null);
            }
            return new DiagnosisDetectionResponse(
                    prediction.className(), prediction.confidence(),
                    prediction.x(), prediction.y(), prediction.width(), prediction.height());
        }).toList();
    }

    private DiagnosisStatus determineStatus(DiagnosisDetectionResponse topDetection) {
        if (topDetection == null) return DiagnosisStatus.NO_DETECTION;
        return topDetection.confidence() >= confidenceThreshold
                ? DiagnosisStatus.DETECTED
                : DiagnosisStatus.UNCERTAIN;
    }

    private String writePredictions(List<DiagnosisDetectionResponse> detections) {
        try {
            return objectMapper.writeValueAsString(detections);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Impossible d’enregistrer les prédictions du diagnostic.", ex);
        }
    }

    private List<DiagnosisDetectionResponse> readPredictions(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Les prédictions enregistrées sont illisibles.", ex);
        }
    }

    private DiagnosisResponse toResponse(Diagnosis diagnosis) {
        List<DiagnosisDetectionResponse> detections = readPredictions(diagnosis.getPredictionsJson());
        DiagnosisStatus status = DiagnosisStatus.valueOf(diagnosis.getStatus());
        DiagnosisDetectionResponse top = detections.stream()
                .max(Comparator.comparingDouble(DiagnosisDetectionResponse::confidence))
                .orElse(null);
        DiseaseInfo diseaseInfo = diseaseInfo(diagnosis.getDiseaseName(), status);
        String message = switch (status) {
            case NO_DETECTION -> "Aucune des maladies connues par le modèle n'a été détectée. "
                    + "Cela ne garantit pas que l'arbre est sain.";
            case UNCERTAIN -> "Diagnostic incertain. Une vérification par un spécialiste est recommandée.";
            case DETECTED -> "Le modèle a détecté une classe à confirmer par un spécialiste.";
        };
        return new DiagnosisResponse(
                diagnosis.getKey().getId(),
                diagnosis.getOrchardId(),
                diagnosis.getOrchardName(),
                diagnosis.getImageType(),
                diagnosis.getDiseaseName(),
                diagnosis.getConfidence(),
                diagnosis.getDetectionCount() == null ? 0 : diagnosis.getDetectionCount(),
                diagnosis.getImageWidth() == null ? 0 : diagnosis.getImageWidth(),
                diagnosis.getImageHeight() == null ? 0 : diagnosis.getImageHeight(),
                status,
                detections,
                diseaseInfo.description(),
                diseaseInfo.symptoms(),
                diseaseInfo.recommendations(),
                message,
                confidenceThreshold,
                diagnosis.getCreatedAt(),
                "/api/diagnoses/" + diagnosis.getKey().getId() + "/image",
                DISCLAIMER);
    }

    private DiseaseInfo diseaseInfo(String className, DiagnosisStatus status) {
        if (status == DiagnosisStatus.NO_DETECTION) {
            return new DiseaseInfo(
                    "Aucune classe de maladie n’a été renvoyée par le modèle.",
                    List.of(),
                    List.of("Surveillez régulièrement le feuillage, les rameaux et les fruits.",
                            "En cas de symptômes persistants, demandez l’avis d’un spécialiste."));
        }
        String normalized = className == null ? "" : className.toLowerCase(Locale.ROOT);
        if (normalized.contains("peacock") || normalized.contains("cycloconium")
                || normalized.contains("oeil de paon") || normalized.contains("œil de paon")) {
            return new DiseaseInfo(
                    "Classe associée à la tache foliaire dite œil de paon, à confirmer sur le terrain.",
                    List.of("Des taches circulaires peuvent apparaître sur les feuilles; leur aspect varie selon le stade."),
                    List.of("Photographiez plusieurs feuilles avec une bonne lumière.",
                            "Faites confirmer l’identification par un conseiller agricole avant tout traitement.",
                            "Évitez d’appliquer un produit sans recommandation locale autorisée."));
        }
        if (normalized.contains("anthracnose") || normalized.contains("colletotrichum")) {
            return new DiseaseInfo(
                    "Classe associée à l’anthracnose de l’olivier, à confirmer par un spécialiste.",
                    List.of("Des lésions sur fruits et un dépérissement peuvent être observés selon les conditions."),
                    List.of("Inspectez fruits et rameaux sur plusieurs arbres.",
                            "Faites confirmer la maladie et les mesures adaptées par un conseiller agricole."));
        }
        if (normalized.contains("olive knot") || normalized.contains("olive_knot")
                || normalized.contains("pseudomonas") || normalized.contains("tuberculose")) {
            return new DiseaseInfo(
                    "Classe associée à la tuberculose de l’olivier, à confirmer sur le terrain.",
                    List.of("Des renflements ou excroissances peuvent apparaître sur les rameaux et branches."),
                    List.of("Évitez de déplacer des outils potentiellement contaminés entre arbres.",
                            "Demandez confirmation à un spécialiste avant toute taille ou intervention."));
        }
        if (normalized.contains("fruit fly") || normalized.contains("fruit_fly")
                || normalized.contains("bactrocera") || normalized.contains("mouche")) {
            return new DiseaseInfo(
                    "Classe associée à la mouche de l’olive, à confirmer par observation des fruits.",
                    List.of("Des piqûres ou galeries dans les fruits peuvent être observées."),
                    List.of("Inspectez plusieurs fruits et notez la proportion atteinte.",
                            "Demandez conseil sur la surveillance et les méthodes autorisées dans votre région."));
        }
        return new DiseaseInfo(
                "Libellé renvoyé par le modèle : « " + (className == null ? "inconnu" : className)
                        + " ». Les informations spécifiques à cette classe ne sont pas configurées.",
                List.of("Les symptômes ne peuvent pas être déduits de façon fiable du seul libellé de la classe."),
                List.of("Prenez des photos complémentaires des feuilles, branches et fruits.",
                        "Faites examiner l’arbre par un spécialiste avant toute intervention."));
    }

    private record DiseaseInfo(String description, List<String> symptoms, List<String> recommendations) {}
}
