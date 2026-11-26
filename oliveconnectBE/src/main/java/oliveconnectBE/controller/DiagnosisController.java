package oliveconnectBE.controller;

import oliveconnectBE.dto.DiagnosisImageType;
import oliveconnectBE.dto.DiagnosisPageResponse;
import oliveconnectBE.dto.DiagnosisResponse;
import oliveconnectBE.service.interfaces.DiagnosisService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;

@RestController
@RequestMapping("/api/diagnoses")
public class DiagnosisController {

    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
    };

    private final DiagnosisService diagnosisService;

    public DiagnosisController(DiagnosisService diagnosisService) {
        this.diagnosisService = diagnosisService;
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DiagnosisResponse> analyze(
            Authentication authentication,
            @RequestParam UUID orchardId,
            @RequestParam DiagnosisImageType imageType,
            @RequestParam MultipartFile image) {
        DiagnosisResponse result = diagnosisService.analyze(
                farmerId(authentication), orchardId, imageType, image);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @GetMapping
    public DiagnosisPageResponse findMine(
            Authentication authentication,
            @RequestParam(required = false) UUID orchardId,
            @RequestParam(required = false) String disease,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return diagnosisService.findMine(
                farmerId(authentication), orchardId, disease, fromDate, toDate, page, size);
    }

    @GetMapping("/orchard/{orchardId}")
    public DiagnosisPageResponse findForOrchard(
            Authentication authentication,
            @PathVariable UUID orchardId,
            @RequestParam(required = false) String disease,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return diagnosisService.findForOrchard(
                farmerId(authentication), orchardId, disease, fromDate, toDate, page, size);
    }

    @GetMapping("/{id}")
    public DiagnosisResponse findOne(Authentication authentication, @PathVariable UUID id) {
        return diagnosisService.findOne(farmerId(authentication), id);
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(Authentication authentication, @PathVariable UUID id) {
        byte[] image = diagnosisService.loadImage(farmerId(authentication), id);
        MediaType contentType = isPng(image) ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(contentType)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(image);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable UUID id) {
        diagnosisService.delete(farmerId(authentication), id);
        return ResponseEntity.noContent().build();
    }

    private boolean isPng(byte[] image) {
        return image.length >= PNG_SIGNATURE.length
                && Arrays.equals(PNG_SIGNATURE, Arrays.copyOf(image, PNG_SIGNATURE.length));
    }

    private UUID farmerId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
