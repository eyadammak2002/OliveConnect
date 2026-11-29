package oliveconnectBE.events;

import java.util.Set;
import java.util.UUID;

/**
 * Page à ouvrir au clic sur une notification, calculée côté serveur pour le rôle du destinataire.
 * La route ne pointe que vers des pages autorisées à ce rôle (mêmes règles que app.routes.ts) et, quand la page
 * le permet, vers l'objet exact via un paramètre (ex. {@code /pressoirs?tour=<id>}).
 * {@code referenceId} désigne l'objet à ouvrir : la tournée pour une livraison ou une réception, l'incident,
 * le pressoir, la demande…
 */
public final class NotificationRoutes {

    private static final Set<String> ORCHARD_INFO = Set.of("ORCHARD_ALERT", "DIAGNOSIS_ALERT", "ORCHARD_CREATED",
            "ORCHARD_UPDATED", "ORCHARD_DELETED", "ORCHARD_MATURITY_CHANGED", "ORCHARD_STATUS_CHANGED");

    private NotificationRoutes() { }

    public static String route(String type, String role, UUID referenceId) {
        String t = type == null ? "" : type;
        if (role == null) return null;
        return switch (role) {
            case "MILL_MANAGER" -> millManager(t, referenceId);
            case "COLLECTION_MANAGER" -> collectionManager(t, referenceId);
            case "FARMER" -> t.startsWith("HARVEST_REQUEST") || t.startsWith("TOUR_") || t.startsWith("RECEIPT_")
                    || isIncident(t) ? "/harvest-requests" : null;
            case "TEAM_LEADER" -> teamLeader(t);
            case "LOGISTICS_MANAGER" -> t.startsWith("RESOURCE_") ? "/resources"
                    : t.startsWith("TOUR_") || isIncident(t) ? "/tours" : null;
            case "ADMIN" -> t.startsWith("REGISTRATION") ? "/users"
                    : t.startsWith("TOUR_") || t.startsWith("MILL_") ? "/dashboard/admin" : null;
            default -> null;
        };
    }

    private static String millManager(String t, UUID ref) {
        if (isIncident(t)) return withParam("/pressoirs", "incident", ref);
        if (t.startsWith("MILL_")) return withParam("/pressoirs", "pressoir", ref);
        if (t.startsWith("TOUR_") || t.startsWith("RECEIPT_") || isHarvestProgress(t)) {
            return withParam("/pressoirs", "tour", ref);
        }
        return null;
    }

    private static String collectionManager(String t, UUID ref) {
        if (t.startsWith("HARVEST_REQUEST")) return "/harvest-requests";
        if (t.startsWith("INCIDENT_")) return withParam("/dashboard/collection", "incident", ref);
        if (t.startsWith("RECEIPT_") || t.equals("TOUR_HARVESTED") || t.equals("TOUR_RECEIVED")) {
            return withParam("/pressoirs", "tour", ref);
        }
        if (t.startsWith("MILL_")) return withParam("/pressoirs", "pressoir", ref);
        if (ORCHARD_INFO.contains(t)) return "/orchard-map";
        if (t.startsWith("TOUR_") || t.startsWith("RESOURCE_") || isHarvestProgress(t) || t.startsWith("FIELD_INCIDENT")) {
            return "/tours";
        }
        return null;
    }

    private static String teamLeader(String t) {
        if (isIncident(t)) return "/team-leader/alerts";
        if (t.equals("TOUR_RECEIVED") || t.startsWith("RECEIPT_")) return "/team-leader/history";
        if (t.startsWith("TOUR_") || t.startsWith("HARVEST_REQUEST")) return "/team-leader/tours";
        return null;
    }

    private static boolean isIncident(String t) {
        return t.startsWith("INCIDENT_") || t.startsWith("FIELD_INCIDENT");
    }

    private static boolean isHarvestProgress(String t) {
        return t.equals("HARVEST_QUANTITY_UPDATED") || t.startsWith("ORCHARD_HARVEST_");
    }

    private static String withParam(String path, String name, UUID id) {
        return id == null ? path : path + "?" + name + "=" + id;
    }
}
