package oliveconnectBE.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TourUpdateRequest(
        @NotEmpty List<UUID> harvestRequestIds,
        @NotNull Instant scheduledDate,
        @NotNull UUID teamLeaderId,
        UUID tractorId,
        List<UUID> benneIds,
        List<UUID> workerIds,
        @Size(max = 1000) String resourcesSummary,
        @Size(max = 2000) String notes) { }