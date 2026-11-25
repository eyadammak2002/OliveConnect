package oliveconnectBE.dto;

import java.math.BigDecimal;
import java.util.List;

public record FarmerDashboardResponse(
        int orchardCount,
        int activeOrchardCount,
        int harvestingOrchardCount,
        int urgentOrchardCount,
        int optimalOrchardCount,
        int oliveTreeCount,
        BigDecimal totalArea,
        List<OrchardSummaryResponse> orchards) {
}
