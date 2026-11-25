package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.AgriculturalStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record FarmerProfileResponse(
        UUID userId,
        String email,
        String fullName,
        String firstName,
        String lastName,
        String phone,
        AgriculturalStatus agriculturalStatus,
        String farmName,
        String governorate,
        String delegation,
        String farmAddress,
        BigDecimal totalAreaHectares,
        Integer orchardCount,
        String oliveVarieties,
        Integer oliveTreeCount,
        Instant updatedAt) {
}
