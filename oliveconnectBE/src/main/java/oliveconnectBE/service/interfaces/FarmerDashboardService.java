package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.FarmerDashboardResponse;

import java.util.UUID;

public interface FarmerDashboardService {
    FarmerDashboardResponse findForFarmer(UUID farmerId);
}
