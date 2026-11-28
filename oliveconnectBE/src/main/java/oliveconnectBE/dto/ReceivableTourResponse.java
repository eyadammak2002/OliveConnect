package oliveconnectBE.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Tournée démarrée ou terminée dont les bennes peuvent être réceptionnées au pressoir. */
public record ReceivableTourResponse(UUID tourId, Instant scheduledDate, String status,
                                     String teamLeaderName, Integer harvestedQuantityKg,
                                     String resourcesSummary, double receivedWeightKg,
                                     List<ReceivableBenneResponse> bennes) { }