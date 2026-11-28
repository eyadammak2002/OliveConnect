package oliveconnectBE.controller;

import oliveconnectBE.dto.WeatherDtos.Alert;
import oliveconnectBE.dto.WeatherDtos.Bundle;
import oliveconnectBE.dto.WeatherDtos.Daily;
import oliveconnectBE.dto.WeatherDtos.Hourly;
import oliveconnectBE.dto.WeatherDtos.OrchardWeather;
import oliveconnectBE.dto.WeatherDtos.Recommendation;
import oliveconnectBE.service.impl.WeatherServiceImpl;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/weather")
public class WeatherController {

    private final WeatherServiceImpl weatherService;

    public WeatherController(WeatherServiceImpl weatherService) {
        this.weatherService = weatherService;
    }

    @GetMapping("/current/{orchardId}")
    public Bundle current(Authentication authentication, @PathVariable UUID orchardId) {
        return weatherService.getForFarmer(currentFarmerId(authentication), orchardId, false);
    }

    @GetMapping("/hourly/{orchardId}")
    public List<Hourly> hourly(Authentication authentication, @PathVariable UUID orchardId) {
        return weatherService.getForFarmer(currentFarmerId(authentication), orchardId, false).hourly();
    }

    @GetMapping("/forecast/{orchardId}")
    public List<Daily> forecast(Authentication authentication, @PathVariable UUID orchardId) {
        return weatherService.getForFarmer(currentFarmerId(authentication), orchardId, false).daily();
    }

    @GetMapping("/alerts/{orchardId}")
    public List<Alert> alerts(Authentication authentication, @PathVariable UUID orchardId) {
        return weatherService.getAlerts(currentFarmerId(authentication), orchardId);
    }

    @GetMapping("/recommendations/{orchardId}")
    public List<Recommendation> recommendations(Authentication authentication, @PathVariable UUID orchardId) {
        return weatherService.getRecommendations(currentFarmerId(authentication), orchardId);
    }

    @GetMapping("/map/{farmerId}")
    public List<OrchardWeather> map(Authentication authentication, @PathVariable UUID farmerId) {
        UUID authenticatedFarmerId = currentFarmerId(authentication);
        if (!authenticatedFarmerId.equals(farmerId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Vous ne pouvez consulter que la météo de vos vergers.");
        }
        return weatherService.getFarmerMap(authenticatedFarmerId);
    }

    @PostMapping("/refresh/{orchardId}")
    public Bundle refresh(Authentication authentication, @PathVariable UUID orchardId) {
        return weatherService.getForFarmer(currentFarmerId(authentication), orchardId, true);
    }

    private UUID currentFarmerId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
