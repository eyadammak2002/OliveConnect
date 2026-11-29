package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.PressoirDtos.PressoirOverview;
import oliveconnectBE.dto.PressoirDtos.PressoirReceptionRequest;
import oliveconnectBE.dto.ReceivableTourResponse;
import oliveconnectBE.dto.ReceiptRequest;
import oliveconnectBE.dto.ReceiptResponse;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ReceiptService {
    ReceiptResponse register(ReceiptRequest request, UUID receivedBy);
    List<PressoirOverview> pressoirOverview();
    ReceiptResponse receiveTour(UUID tourId, PressoirReceptionRequest request, UUID receivedBy);
    List<ReceiptResponse> findByMillAndDay(UUID millId, LocalDate day);
    List<ReceiptResponse> findByTour(UUID tourId);
    List<ReceivableTourResponse> findReceivableTours();

    /** Correction, validation, refus ou clôture de la réception d'une tournée (responsable du pressoir). */
    ReceiptResponse updateTourReceipt(UUID tourId, oliveconnectBE.dto.PressoirDtos.ReceiptUpdateRequest request,
                                      UUID actorId);
}