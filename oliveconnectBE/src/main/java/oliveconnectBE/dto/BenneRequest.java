package oliveconnectBE.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;

public record BenneRequest(

    @NotBlank(message = "La référence est obligatoire")
    String reference,

    @NotBlank(message = "Le type est obligatoire")
    @Pattern(
        regexp = "^(Benne à olives|Benne agricole standard|Benne basculante|Benne à fond ouvrant|Benne à ridelles)$",
        message = "Le type de benne sélectionné est invalide"
    )
    String type,

    @NotNull(message = "La capacité est obligatoire")
    @Positive(message = "La capacité doit être positive")
    Double capacity,

    String registrationNumber,

    Boolean available

) {}