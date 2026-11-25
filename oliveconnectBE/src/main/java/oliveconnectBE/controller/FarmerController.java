package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.dto.FarmerProfileRequest;
import oliveconnectBE.dto.FarmerProfileResponse;
import oliveconnectBE.service.interfaces.FarmerService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/farmers")
public class FarmerController {

    private final FarmerService farmerService;

    public FarmerController(FarmerService farmerService) {
        this.farmerService = farmerService;
    }

    @GetMapping("/me")
    public FarmerProfileResponse findMine(Authentication authentication) {
        return farmerService.findMine(currentUserId(authentication));
    }

    @PutMapping("/me")
    public FarmerProfileResponse updateMine(
            Authentication authentication,
            @Valid @RequestBody FarmerProfileRequest request) {
        return farmerService.updateMine(currentUserId(authentication), request);
    }

    @GetMapping
    public List<FarmerProfileResponse> findAll() {
        return farmerService.findAll();
    }

    @GetMapping("/{farmerId}")
    public FarmerProfileResponse findById(@PathVariable UUID farmerId) {
        return farmerService.findById(farmerId);
    }

    @PutMapping("/{farmerId}")
    public FarmerProfileResponse update(
            @PathVariable UUID farmerId,
            @Valid @RequestBody FarmerProfileRequest request) {
        return farmerService.update(farmerId, request);
    }

    private UUID currentUserId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
