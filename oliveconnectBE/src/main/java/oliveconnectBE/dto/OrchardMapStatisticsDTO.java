package oliveconnectBE.dto;

public record OrchardMapStatisticsDTO(
        long totalOrchards,
        long pendingHarvestCount,
        long optimalMaturityCount,
        long urgentAlertCount) {
}
