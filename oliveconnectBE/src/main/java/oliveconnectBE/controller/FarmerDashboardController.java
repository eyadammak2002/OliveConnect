package oliveconnectBE.controller;

import oliveconnectBE.dto.FarmerDashboardResponse;
import oliveconnectBE.service.interfaces.FarmerDashboardService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/dashboard")
public class FarmerDashboardController {

    private final FarmerDashboardService dashboardService;

    public FarmerDashboardController(FarmerDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/farmer")
    public FarmerDashboardResponse findFarmerDashboard(Authentication authentication) {
        return dashboardService.findForFarmer(UUID.fromString(authentication.getName()));
    }
}