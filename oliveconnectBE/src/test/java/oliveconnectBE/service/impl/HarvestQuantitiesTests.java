package oliveconnectBE.service.impl;

import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.TourStop;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Règle unique de la quantité récoltée (terrain), distincte de la quantité réceptionnée (pressoir). */
class HarvestQuantitiesTests {

    @Test
    void perOrchardEntriesPrevailOverClosureTotal() {
        Tour tour = tour(TourStatus.COMPLETED, 9999, stop(1200.0), stop(800.0));
        assertEquals(2000.0, HarvestQuantities.harvestedKg(tour));
        assertTrue(HarvestQuantities.declaredOnlyKg(tour).isEmpty());
    }

    @Test
    void closureTotalCountsOnlyForCompletedTourWithoutEntries() {
        assertEquals(1500.0, HarvestQuantities.harvestedKg(tour(TourStatus.COMPLETED, 1500, stop(null))));
        assertNull(HarvestQuantities.harvestedKg(tour(TourStatus.IN_PROGRESS, 1500, stop(null))));
    }

    @Test
    void plannedOrUnrecordedToursAreNotHarvests() {
        assertNull(HarvestQuantities.harvestedKg(tour(TourStatus.PLANNED, null, stop(null))));
        assertNull(HarvestQuantities.harvestedKg(tour(TourStatus.COMPLETED, null, stop(null))));
        assertNull(HarvestQuantities.harvestedKg(List.of(tour(TourStatus.PLANNED, null, stop(null)))));
    }

    @Test
    void partialEntriesOfATourInProgressAreRealHarvest() {
        assertEquals(300.0, HarvestQuantities.harvestedKg(tour(TourStatus.IN_PROGRESS, null, stop(300.0), stop(null))));
    }

    @Test
    void toursAreSummedOnceEach() {
        List<Tour> tours = List.of(tour(TourStatus.COMPLETED, 4200, stop(3000.0), stop(1000.0)),
                tour(TourStatus.COMPLETED, 500, stop(null)));
        assertEquals(4500.0, HarvestQuantities.harvestedKg(tours));
    }

    private static Tour tour(TourStatus status, Integer declaredKg, TourStop... stops) {
        Tour tour = new Tour();
        tour.setStatus(status);
        tour.setHarvestedQuantityKg(declaredKg);
        tour.setStops(new ArrayList<>(List.of(stops)));
        return tour;
    }

    private static TourStop stop(Double kg) {
        return TourStop.builder().harvestedQuantity(kg).build();
    }
}
