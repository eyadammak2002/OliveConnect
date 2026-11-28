package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.ReceiptQuality;

import java.time.LocalDate;
import java.util.Map;

public record MillDaySummary(LocalDate date, int receiptsCount, double totalWeightKg,
                             Map<ReceiptQuality, Double> weightByQuality,
                             double dailyCapacityKg, double availableCapacityKg) { }
