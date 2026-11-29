package oliveconnectBE.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Mise à jour, par le chef d'équipe, de la quantité récoltée sur une étape (verger) d'une tournée en cours.
 *
 * @param harvestedQuantityKg quantité totale récoltée sur ce verger (cumul, en kg)
 * @param completed           {@code true} si la récolte de ce verger est terminée
 */
public record StopHarvestRequest(
        @NotNull @Min(0) @Max(1_000_000) Integer harvestedQuantityKg,
        boolean completed) { }
