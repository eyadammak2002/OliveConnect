package oliveconnectBE.service.impl;

import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;

import java.util.List;
import java.util.Optional;

/**
 * Règle unique de la <b>quantité récoltée</b>, partagée par tous les services (statistiques, suivi des récoltes,
 * supervision des collectes, clôture des tournées).
 * <ol>
 *   <li>Les saisies par verger du chef d'équipe ({@code tour_stop.harvested_quantity}) font foi : la quantité
 *       récoltée d'une collecte est leur somme dès qu'au moins un verger a été saisi.</li>
 *   <li>Une collecte terminée sans aucune saisie par verger compte pour le total déclaré à la clôture par le chef
 *       d'équipe ({@code tours.harvested_quantity_kg}), non attribuable à un verger.</li>
 *   <li>Sinon la quantité est non renseignée ({@code null}) : jamais 0, jamais une estimation.</li>
 * </ol>
 * La quantité réceptionnée au pressoir (réceptions) est une mesure distincte, jamais ajoutée ni substituée.
 */
public final class HarvestQuantities {

    private HarvestQuantities() {
    }

    /** Somme des saisies par verger, absente si aucun verger n'a été saisi. */
    public static Optional<Double> recordedStopsKg(Tour tour) {
        double sum = 0;
        boolean any = false;
        for (TourStop stop : stops(tour)) {
            if (stop.getHarvestedQuantity() == null) continue;
            sum += stop.getHarvestedQuantity();
            any = true;
        }
        return any ? Optional.of(sum) : Optional.empty();
    }

    /** Total déclaré à la clôture, retenu seulement pour une collecte terminée sans saisie par verger. */
    public static Optional<Double> declaredOnlyKg(Tour tour) {
        if (recordedStopsKg(tour).isPresent()) return Optional.empty();
        if (tour.getStatus() != TourStatus.COMPLETED || tour.getHarvestedQuantityKg() == null) return Optional.empty();
        return Optional.of(tour.getHarvestedQuantityKg().doubleValue());
    }

    /** Quantité récoltée d'une collecte (kg) selon la règle ci-dessus ; {@code null} si non renseignée. */
    public static Double harvestedKg(Tour tour) {
        return recordedStopsKg(tour).or(() -> declaredOnlyKg(tour)).orElse(null);
    }

    /** Quantité récoltée de plusieurs collectes (kg) ; {@code null} si aucune n'est renseignée. */
    public static Double harvestedKg(List<Tour> tours) {
        double sum = 0;
        boolean any = false;
        for (Tour tour : tours) {
            Double kg = harvestedKg(tour);
            if (kg == null) continue;
            sum += kg;
            any = true;
        }
        return any ? sum : null;
    }

    private static List<TourStop> stops(Tour tour) {
        return tour.getStops() == null ? List.of() : tour.getStops();
    }
}
