package oliveconnectBE.dto;

import jakarta.validation.constraints.Size;

public record HarvestRequestDecision(@Size(max = 1000) String reason) { }