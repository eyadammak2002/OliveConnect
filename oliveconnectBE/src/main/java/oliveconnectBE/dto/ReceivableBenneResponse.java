package oliveconnectBE.dto;

import java.util.UUID;

/** Benne d'une tournée, proposée au responsable du pressoir ; received = déjà réceptionnée. */
public record ReceivableBenneResponse(UUID id, String reference, Double capacity, boolean received) { }