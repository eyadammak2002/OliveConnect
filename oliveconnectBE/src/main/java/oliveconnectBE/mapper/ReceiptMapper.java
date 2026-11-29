package oliveconnectBE.mapper;

import oliveconnectBE.entities.enums.ReceiptStatus;

import oliveconnectBE.dto.ReceiptRequest;
import oliveconnectBE.dto.ReceiptResponse;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.ReceiptByMillDayKey;
import oliveconnectBE.entities.ReceiptByTour;
import oliveconnectBE.entities.ReceiptByTourKey;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Component
public class ReceiptMapper {

    public ReceiptByMillDay toByMillDay(UUID receiptId, Instant receivedAt, LocalDate day,
                                        UUID receivedBy, ReceiptRequest r) {
        ReceiptByMillDay row = new ReceiptByMillDay();
        row.setKey(new ReceiptByMillDayKey(r.millId(), day, receivedAt, receiptId));
        row.setTourId(r.tourId());
        row.setBenneReference(r.benneReference().trim());
        row.setWeightKg(r.weightKg());
        row.setQuality(r.quality());
        row.setAcidityPercent(r.acidityPercent());
        row.setNotes(r.notes() == null || r.notes().isBlank() ? null : r.notes().trim());
        row.setReceivedBy(receivedBy);
        row.setStatus(ReceiptStatus.RECEIVED);
        row.setUpdatedAt(receivedAt);
        return row;
    }

    public ReceiptByTour toByTour(UUID receiptId, Instant receivedAt, UUID receivedBy, ReceiptRequest r) {
        ReceiptByTour row = new ReceiptByTour();
        row.setKey(new ReceiptByTourKey(r.tourId(), receivedAt, receiptId));
        row.setMillId(r.millId());
        row.setBenneReference(r.benneReference().trim());
        row.setWeightKg(r.weightKg());
        row.setQuality(r.quality());
        row.setAcidityPercent(r.acidityPercent());
        row.setNotes(r.notes() == null || r.notes().isBlank() ? null : r.notes().trim());
        row.setReceivedBy(receivedBy);
        row.setStatus(ReceiptStatus.RECEIVED);
        row.setUpdatedAt(receivedAt);
        return row;
    }

    public ReceiptResponse toResponse(ReceiptByMillDay e) {
        ReceiptByMillDayKey k = e.getKey();
        return new ReceiptResponse(k.getReceiptId(), k.getMillId(), e.getTourId(), e.getBenneReference(),
                e.getWeightKg(), e.getQuality(), e.getAcidityPercent(), e.getNotes(),
                e.getReceivedBy(), k.getReceivedAt(), e.effectiveStatus(), e.getStatusReason(), e.getUpdatedAt());
    }

    public ReceiptResponse toResponse(ReceiptByTour e) {
        ReceiptByTourKey k = e.getKey();
        return new ReceiptResponse(k.getReceiptId(), e.getMillId(), k.getTourId(), e.getBenneReference(),
                e.getWeightKg(), e.getQuality(), e.getAcidityPercent(), e.getNotes(),
                e.getReceivedBy(), k.getReceivedAt(), e.effectiveStatus(), e.getStatusReason(), e.getUpdatedAt());
    }
}
