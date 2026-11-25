package oliveconnectBE.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import oliveconnectBE.entities.enums.AgriculturalStatus;

import java.math.BigDecimal;

public record RegistrationRequestSubmission(
        @NotBlank @Email @Size(max = 320) String email,
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @NotBlank @Pattern(regexp = "^[+0-9][0-9 ()-]{6,19}$") String phone,
        @NotNull AgriculturalStatus agriculturalStatus,
        @NotBlank @Size(max = 150) String farmName,
        @NotBlank @Size(max = 100) String governorate,
        @NotBlank @Size(max = 100) String delegation,
        @NotBlank @Size(max = 250) String farmAddress,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal totalAreaHectares,
        @NotNull @Min(1) Integer orchardCount,
        @NotBlank @Size(max = 500) String oliveVarieties,
        @NotNull @Min(1) Integer oliveTreeCount) {
}
