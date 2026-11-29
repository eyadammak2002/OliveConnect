package oliveconnectBE.events;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Redirections : chaque notification ouvre la fiche exacte, sur une page autorisée au rôle du destinataire. */
class NotificationRoutesTests {

    private final UUID id = UUID.fromString("11111111-2222-3333-4444-555555555555");

    @Test
    void millManagerOpensTheExactDeliveryReceptionIncidentOrMill() {
        assertEquals("/pressoirs?tour=" + id, NotificationRoutes.route("TOUR_PLANNED", "MILL_MANAGER", id));
        assertEquals("/pressoirs?tour=" + id, NotificationRoutes.route("TOUR_RESCHEDULED", "MILL_MANAGER", id));
        assertEquals("/pressoirs?tour=" + id, NotificationRoutes.route("TOUR_COMPLETED", "MILL_MANAGER", id));
        assertEquals("/pressoirs?tour=" + id, NotificationRoutes.route("RECEIPT_VALIDATED", "MILL_MANAGER", id));
        assertEquals("/pressoirs?tour=" + id, NotificationRoutes.route("HARVEST_QUANTITY_UPDATED", "MILL_MANAGER", id));
        assertEquals("/pressoirs?incident=" + id, NotificationRoutes.route("INCIDENT_RESOLVED", "MILL_MANAGER", id));
        assertEquals("/pressoirs?pressoir=" + id, NotificationRoutes.route("MILL_CAPACITY_UPDATED", "MILL_MANAGER", id));
    }

    @Test
    void millManagerNeverGetsALinkToAPageHeCannotOpen() {
        // Pages réservées à d'autres rôles : demandes de récolte, carte des alertes, ressources.
        assertNull(NotificationRoutes.route("HARVEST_REQUEST_CREATED", "MILL_MANAGER", id));
        assertNull(NotificationRoutes.route("ORCHARD_ALERT", "MILL_MANAGER", id));
        assertNull(NotificationRoutes.route("RESOURCE_UNAVAILABLE", "MILL_MANAGER", id));
    }

    @Test
    void collectionManagerRoutes() {
        assertEquals("/pressoirs?tour=" + id, NotificationRoutes.route("RECEIPT_REFUSED", "COLLECTION_MANAGER", id));
        assertEquals("/pressoirs?pressoir=" + id, NotificationRoutes.route("MILL_STATUS_CHANGED", "COLLECTION_MANAGER", id));
        assertEquals("/dashboard/collection?incident=" + id, NotificationRoutes.route("INCIDENT_REPORTED", "COLLECTION_MANAGER", id));
        assertEquals("/harvest-requests", NotificationRoutes.route("HARVEST_REQUEST_UPDATED", "COLLECTION_MANAGER", id));
        assertEquals("/tours", NotificationRoutes.route("TOUR_STARTED", "COLLECTION_MANAGER", id));
        assertEquals("/orchard-map", NotificationRoutes.route("ORCHARD_ALERT", "COLLECTION_MANAGER", id));
    }

    @Test
    void otherRoles() {
        assertEquals("/harvest-requests", NotificationRoutes.route("RECEIPT_CLOSED", "FARMER", id));
        assertEquals("/team-leader/history", NotificationRoutes.route("RECEIPT_UPDATED", "TEAM_LEADER", id));
        assertEquals("/team-leader/alerts", NotificationRoutes.route("INCIDENT_STATUS_CHANGED", "TEAM_LEADER", id));
        assertEquals("/resources", NotificationRoutes.route("RESOURCE_UNAVAILABLE", "LOGISTICS_MANAGER", id));
        assertEquals("/users", NotificationRoutes.route("REGISTRATION_REQUEST", "ADMIN", id));
        assertNull(NotificationRoutes.route("TOUR_PLANNED", null, id));
    }

    @Test
    void withoutReferenceTheListPageIsOpened() {
        assertEquals("/pressoirs", NotificationRoutes.route("TOUR_CANCELLED", "MILL_MANAGER", null));
    }
}
