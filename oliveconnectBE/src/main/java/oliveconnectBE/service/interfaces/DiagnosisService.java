package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.DiagnosisImageType;
import oliveconnectBE.dto.DiagnosisPageResponse;
import oliveconnectBE.dto.DiagnosisResponse;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.UUID;

public interface DiagnosisService {
    DiagnosisResponse analyze(UUID farmerId, UUID orchardId, DiagnosisImageType imageType, MultipartFile image);
    DiagnosisPageResponse findMine(
            UUID farmerId, UUID orchardId, String disease, LocalDate fromDate, LocalDate toDate, int page, int size);
    DiagnosisPageResponse findForOrchard(
            UUID farmerId, UUID orchardId, String disease, LocalDate fromDate, LocalDate toDate, int page, int size);
    DiagnosisResponse findOne(UUID farmerId, UUID diagnosisId);
    byte[] loadImage(UUID farmerId, UUID diagnosisId);
    void delete(UUID farmerId, UUID diagnosisId);
}
