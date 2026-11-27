package oliveconnectBE.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TourCompletionRequest(
        @NotNull @Min(0) Integer harvestedQuantityKg,
        @Size(max = 2000) String notes) { }