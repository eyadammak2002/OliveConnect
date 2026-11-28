package oliveconnectBE.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record MillRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 200) String location,
        @NotNull @PositiveOrZero Double dailyCapacityKg,
        Boolean active) { }
