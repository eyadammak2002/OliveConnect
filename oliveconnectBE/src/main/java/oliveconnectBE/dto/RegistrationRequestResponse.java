package oliveconnectBE.dto;

import oliveconnectBE.entities.enums.RegistrationRequestStatus;
import oliveconnectBE.entities.enums.AgriculturalStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record RegistrationRequestResponse(
        String email,
        String fullName,
        Instant requestedAt,
        RegistrationRequestStatus status,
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
        boolean hasSupportingDocument) {
}
