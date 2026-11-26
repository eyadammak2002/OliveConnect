package oliveconnectBE.dto;

import java.util.List;

public record DiagnosisPageResponse(
        List<DiagnosisResponse> items,
        int page,
        int size,
        long totalItems,
        int totalPages) {
}
