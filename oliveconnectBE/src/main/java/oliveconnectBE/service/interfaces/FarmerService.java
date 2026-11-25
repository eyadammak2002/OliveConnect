package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.FarmerProfileRequest;
import oliveconnectBE.dto.FarmerProfileResponse;

import java.util.List;
import java.util.UUID;

public interface FarmerService {
    FarmerProfileResponse findMine(UUID userId);
    FarmerProfileResponse updateMine(UUID userId, FarmerProfileRequest request);
    List<FarmerProfileResponse> findAll();
    FarmerProfileResponse findById(UUID farmerId);
    FarmerProfileResponse update(UUID farmerId, FarmerProfileRequest request);
}
