package oliveconnectBE.events;

import oliveconnectBE.config.ResourceTime;
import oliveconnectBE.dao.IncidentRepository;
import oliveconnectBE.dao.ReceiptByTourRepository;
import oliveconnectBE.dao.TourAllRepository;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.Incident;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.ReceiptByTour;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.TourAll;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.IncidentPriority;
import oliveconnectBE.entities.enums.IncidentStatus;
import oliveconnectBE.entities.enums.NotificationDirection;
import oliveconnectBE.entities.enums.NotificationPriority;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Détection automatique des transitions : chaque point d'écriture d'un objet métier transmet l'état avant et
 * l'état après ; le tracker compare les deux, déduit l'événement (changement de statut ou modification
 * significative à statut constant) et ses destinataires. Le responsable de collecte est destinataire de tout
 * ce qui touche la collecte ; les autres rôles reçoivent ce qui relève de leurs responsabilités.
 */
@Component
public class BusinessEventTracker {

    private static final Logger log = LoggerFactory.getLogger(BusinessEventTracker.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH);
    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.FRENCH);
    private static final Role CM = Role.COLLECTION_MANAGER;

    private final BusinessEventPublisher publisher;
    private final IncidentRepository incidents;
    private final ReceiptByTourRepository receiptsByTour;
    private final TourAllRepository toursAll;

    public BusinessEventTracker(BusinessEventPublisher publisher, IncidentRepository incidents,
                                ReceiptByTourRepository receiptsByTour, TourAllRepository toursAll) {
        this.publisher = publisher;
        this.incidents = incidents;
        this.receiptsByTour = receiptsByTour;
        this.toursAll = toursAll;
    }

    /** true si les écritures en cours doivent être suivies (sinon inutile de relire l'ancien état). */
    public boolean isTracking() {
        return publisher.isTracking();
    }

    // =====================================================================================  tournées

    public void tourSaved(Tour before, Tour after) {
        if (after == null || !isTracking()) return;
        safely("tournée", () -> publisher.publishAll(diffTour(before, after)));
    }

    List<BusinessEvent> diffTour(Tour b, Tour a) {
        List<BusinessEvent> out = new ArrayList<>();
        if (b == null) {
            out.add(tourEvent(a, "TOUR_PLANNED", null, a.getStatus())
                    .text("Tournée planifiée", label(a) + " planifiée : " + stops(a).size() + " verger(s), "
                            + kg(estimatedKg(a)) + " estimés, " + resourceCount(a) + " ressource(s)"
                            + pressoir(a) + ".")
                    .notifyRoles(CM, Role.MILL_MANAGER));
            return out;
        }
        if (b.getStatus() != a.getStatus()) {
            out.add(tourTransition(b, a));
            return out;
        }
        if (a.getStatus() == TourStatus.PLANNED || a.getStatus() == TourStatus.IN_PROGRESS) {
            BusinessEvent structural = tourStructuralChange(b, a);
            if (structural != null) out.add(structural);
        }
        if (a.getStatus() == TourStatus.IN_PROGRESS) out.addAll(stopProgress(b, a));
        if (a.getStatus() == TourStatus.COMPLETED
                && !Objects.equals(b.getHarvestedQuantityKg(), a.getHarvestedQuantityKg())) {
            out.add(tourEvent(a, "HARVEST_QUANTITY_UPDATED", a.getStatus(), a.getStatus())
                    .text("Quantité récoltée corrigée", label(a) + " : " + kgOrDash(b.getHarvestedQuantityKg())
                            + " → " + kgOrDash(a.getHarvestedQuantityKg()) + ".")
                    .notifyRoles(CM, Role.MILL_MANAGER));
        }
        return out;
    }

    private BusinessEvent tourTransition(Tour b, Tour a) {
        TourStatus to = a.getStatus();
        if (to == TourStatus.IN_PROGRESS) {
            return tourEvent(a, "TOUR_STARTED", b.getStatus(), to)
                    .text("Tournée démarrée", label(a) + " a démarré : " + stops(a).size() + " verger(s) à récolter"
                            + pressoir(a) + ". Ressources engagées : " + resourceNames(a) + ".")
                    .notifyRoles(CM, Role.LOGISTICS_MANAGER, Role.MILL_MANAGER);
        }
        if (to == TourStatus.COMPLETED) return tourCompleted(b, a);
        if (to == TourStatus.CANCELLED) {
            return tourEvent(a, "TOUR_CANCELLED", b.getStatus(), to)
                    .text("Tournée annulée", label(a) + " a été annulée (" + stops(a).size()
                            + " verger(s) remis en attente de planification).")
                    .notifyRoles(CM, Role.MILL_MANAGER);
        }
        return tourEvent(a, "TOUR_STATUS_CHANGED", b.getStatus(), to)
                .text("Statut de tournée modifié", label(a) + " : " + tourStatus(b.getStatus()) + " → "
                        + tourStatus(to) + ".")
                .notifyRoles(CM, Role.MILL_MANAGER);
    }

    /** Clôture : bilan complet pour le responsable de collecte, confirmation au chef d'équipe. */
    private BusinessEvent tourCompleted(Tour b, Tour a) {
        List<TourStop> stops = stops(a);
        long done = stops.stream().filter(s -> s.getStatus() == HarvestRequestStatus.COMPLETED).count();
        double harvested = a.getHarvestedQuantityKg() != null ? a.getHarvestedQuantityKg() : harvestedKg(a);
        long incidentCount = countIncidents(a.getId());
        double received = receivedKg(a.getId());
        String delivery = received > 0 ? "réceptionnée au pressoir (" + kg(received) + ")" : "en attente de réception";
        Instant closedAt = a.getUpdatedAt() != null ? a.getUpdatedAt() : Instant.now();
        return tourEvent(a, "TOUR_COMPLETED", b.getStatus(), a.getStatus())
                .text("Tournée terminée — bilan",
                        "Tournée #" + shortId(a.getId()) + " du " + day(a.getScheduledDate()) + " clôturée le "
                                + dayTime(closedAt) + " · " + done + "/" + stops.size() + " verger(s) terminé(s) · "
                                + kg(harvested) + " récoltés · " + incidentCount + " incident(s) · chef d'équipe "
                                + nz(a.getTeamLeaderName()) + pressoir(a) + " · livraison " + delivery + ".")
                .meta("closedAt", closedAt)
                .meta("orchards", stops.size())
                .meta("orchardsCompleted", done)
                .meta("harvestedKg", Math.round(harvested))
                .meta("incidents", incidentCount)
                .meta("deliveryStatus", received > 0 ? "RECEIVED" : "PENDING")
                .notifyRoles(CM, Role.LOGISTICS_MANAGER, Role.MILL_MANAGER)
                .notifyUsers(a.getTeamLeaderId());
    }

    private BusinessEvent tourStructuralChange(Tour b, Tour a) {
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(b.getScheduledDate(), a.getScheduledDate())) {
            changes.add("date " + dayTime(b.getScheduledDate()) + " → " + dayTime(a.getScheduledDate()));
        }
        if (!Objects.equals(b.getTeamLeaderId(), a.getTeamLeaderId())) {
            changes.add("chef d'équipe " + nz(b.getTeamLeaderName()) + " → " + nz(a.getTeamLeaderName()));
        }
        if (!Objects.equals(b.getPressoirId(), a.getPressoirId())) {
            changes.add("pressoir " + nz(b.getPressoirName()) + " → " + nz(a.getPressoirName()));
        }
        Map<UUID, TourStop> before = stopsById(b);
        Map<UUID, TourStop> after = stopsById(a);
        List<String> added = after.keySet().stream().filter(id -> !before.containsKey(id))
                .map(id -> nz(after.get(id).getOrchardName())).toList();
        List<UUID> removedIds = before.keySet().stream().filter(id -> !after.containsKey(id)).toList();
        if (!added.isEmpty()) changes.add("verger(s) ajouté(s) : " + String.join(", ", added));
        if (!removedIds.isEmpty()) {
            changes.add("verger(s) retiré(s) : " + removedIds.stream()
                    .map(id -> nz(before.get(id).getOrchardName())).collect(Collectors.joining(", ")));
        }
        boolean resourcesChanged = !resourceIds(b).equals(resourceIds(a));
        if (resourcesChanged) changes.add("ressources : " + resourceNames(a));
        if (!Objects.equals(b.getNotes(), a.getNotes())) changes.add("notes mises à jour");
        if (changes.isEmpty()) return null;

        boolean onlyResources = resourcesChanged && changes.size() == 1;
        boolean rescheduled = !Objects.equals(b.getScheduledDate(), a.getScheduledDate());
        String type = onlyResources ? "TOUR_RESOURCES_CHANGED" : rescheduled ? "TOUR_RESCHEDULED" : "TOUR_UPDATED";
        String title = onlyResources ? "Ressources de tournée modifiées" : rescheduled ? "Livraison reportée" : "Tournée modifiée";
        BusinessEvent event = tourEvent(a, type, a.getStatus(), a.getStatus())
                .text(title,
                        label(a) + " (" + tourStatus(a.getStatus()).toLowerCase(Locale.FRENCH) + ") : "
                                + String.join(" ; ", changes) + ".")
                .related(removedIds)
                .notifyRoles(CM);
        if (!onlyResources) event.notifyRoles(Role.MILL_MANAGER);
        if (!removedIds.isEmpty() && changes.size() == 1) {
            event.meta("onlyRemovedRequests", removedIds.stream().map(UUID::toString).collect(Collectors.joining(",")));
        }
        return event;
    }

    /** Pendant la tournée : chaque verger qui avance (quantité, état) produit un événement. */
    private List<BusinessEvent> stopProgress(Tour b, Tour a) {
        List<BusinessEvent> out = new ArrayList<>();
        Map<UUID, TourStop> before = stopsById(b);
        List<TourStop> all = stops(a);
        long done = all.stream().filter(s -> s.getStatus() == HarvestRequestStatus.COMPLETED).count();
        String progress = " Progression : " + done + "/" + all.size() + " verger(s) terminé(s), " + kg(harvestedKg(a))
                + " récoltés au total.";
        for (TourStop stop : all) {
            TourStop old = before.get(stop.getRequestId());
            if (old == null) continue;
            boolean qtyChanged = !Objects.equals(old.getHarvestedQuantity(), stop.getHarvestedQuantity());
            boolean nowDone = stop.getStatus() == HarvestRequestStatus.COMPLETED
                    && old.getStatus() != HarvestRequestStatus.COMPLETED;
            boolean reopened = old.getStatus() == HarvestRequestStatus.COMPLETED
                    && stop.getStatus() != HarvestRequestStatus.COMPLETED;
            if (!qtyChanged && !nowDone && !reopened) continue;
            String orchard = "Verger « " + nz(stop.getOrchardName()) + " » (" + nz(stop.getFarmerName()) + ")";
            BusinessEvent event;
            if (nowDone) {
                event = stopEvent(a, stop, "ORCHARD_HARVEST_COMPLETED", old, "Verger récolté",
                        orchard + " terminé : " + kgOrDash(stop.getHarvestedQuantity()) + "." + progress);
            } else if (reopened) {
                event = stopEvent(a, stop, "ORCHARD_HARVEST_REOPENED", old, "Verger rouvert",
                        orchard + " repassé en cours de récolte (" + kgOrDash(stop.getHarvestedQuantity()) + ")."
                                + progress);
            } else {
                event = stopEvent(a, stop, "HARVEST_QUANTITY_UPDATED", old, "Quantité récoltée mise à jour",
                        orchard + " : " + kgOrDash(old.getHarvestedQuantity()) + " → "
                                + kgOrDash(stop.getHarvestedQuantity()) + " (récolte partielle)." + progress);
            }
            out.add(event);
        }
        return out;
    }

    private BusinessEvent stopEvent(Tour a, TourStop stop, String type, TourStop old, String title, String text) {
        UUID entityId = stop.getOrchardId() != null ? stop.getOrchardId() : stop.getRequestId();
        return BusinessEvent.of(BusinessEntityType.ORCHARD, entityId, type)
                .transition(old.getStatus(), stop.getStatus())
                .text(title, text)
                .reference(a.getId())
                .related(a.getId(), stop.getRequestId())
                .meta("tourId", a.getId())
                .meta("requestId", stop.getRequestId())
                .meta("harvestedKg", stop.getHarvestedQuantity())
                .notifyRoles(CM, Role.MILL_MANAGER);
    }

    /** Retard : tournée encore planifiée longtemps après son heure de départ (tâche planifiée). */
    public void tourDelayed(Tour tour, long minutesLate) {
        safely("retard", () -> publisher.publish(tourEvent(tour, "TOUR_DELAYED", tour.getStatus(), tour.getStatus())
                .text("Retard de collecte", label(tour) + " n'a pas démarré : retard de " + minutesLate
                        + " min sur l'heure prévue (" + dayTime(tour.getScheduledDate()) + ").")
                .notifyRoles(CM, Role.MILL_MANAGER)
                .notifyUsers(tour.getTeamLeaderId())));
    }

    private BusinessEvent tourEvent(Tour tour, String type, Object from, Object to) {
        return BusinessEvent.of(BusinessEntityType.TOUR, tour.getId(), type)
                .transition(from, to)
                .related(stops(tour).stream().map(TourStop::getRequestId).toList())
                .meta("tourDate", tour.getScheduledDate())
                .meta("teamLeader", tour.getTeamLeaderName())
                .meta("pressoir", tour.getPressoirName());
    }

    // =====================================================================================  demandes

    public void requestSaved(HarvestRequest before, HarvestRequest after) {
        if (after == null || !isTracking()) return;
        safely("demande", () -> publisher.publishAll(diffRequest(before, after, publisher.currentRole())));
    }

    List<BusinessEvent> diffRequest(HarvestRequest b, HarvestRequest a, String actorRole) {
        List<BusinessEvent> out = new ArrayList<>();
        String orchard = "« " + nz(a.getOrchardName()) + " » (" + nz(a.getFarmerName()) + ")";
        if (b == null) {
            boolean urgent = a.getRequestType() == HarvestRequestType.URGENT;
            out.add(requestEvent(a, "HARVEST_REQUEST_CREATED", null, a.getStatus())
                    .text(urgent ? "Demande de récolte URGENTE" : "Nouvelle demande de récolte",
                            "Demande " + (urgent ? "urgente " : "") + "pour le verger " + orchard + " : "
                                    + kgOrDash(a.getEstimatedQuantityKg()) + ", souhaitée le "
                                    + (a.getPreferredDate() == null ? "—" : DAY.format(a.getPreferredDate()))
                                    + (urgent && a.getUrgencyReason() != null ? ". Motif : " + a.getUrgencyReason() : "")
                                    + ".")
                    // Une demande urgente passe avant les demandes planifiées (sans contourner la validation).
                    .priority(urgent ? NotificationPriority.URGENT : null)
                    .notifyRoles(CM));
            return out;
        }
        if (b.getStatus() != a.getStatus()) {
            out.add(requestTransition(b, a, actorRole, orchard));
            return out;
        }
        if (!Objects.equals(b.getTourStatus(), a.getTourStatus()) || !Objects.equals(b.getTourId(), a.getTourId())) {
            boolean started = a.getTourStatus() == TourStatus.IN_PROGRESS;
            out.add(requestEvent(a, started ? "HARVEST_REQUEST_IN_PROGRESS" : "HARVEST_REQUEST_TOUR_CHANGED",
                    b.getTourStatus(), a.getTourStatus())
                    .text(started ? "Récolte en cours" : "Planification de la demande modifiée",
                            "Demande du verger " + orchard + (started ? " : la récolte a commencé."
                                    : " : tournée " + tourStatus(b.getTourStatus()) + " → " + tourStatus(a.getTourStatus()) + "."))
                    .derivedFromTour(a.getTourId() != null ? a.getTourId() : b.getTourId())
                    .notifyRoles(CM));
        }
        List<String> changes = requestDataChanges(b, a);
        if (!changes.isEmpty()) {
            out.add(requestEvent(a, "HARVEST_REQUEST_UPDATED", a.getStatus(), a.getStatus())
                    .text("Demande de récolte modifiée", "Demande du verger " + orchard + " modifiée : "
                            + String.join(" ; ", changes) + ".")
                    .notifyRoles(CM));
        }
        return out;
    }

    private BusinessEvent requestTransition(HarvestRequest b, HarvestRequest a, String actorRole, String orchard) {
        HarvestRequestStatus to = a.getStatus();
        UUID tourId = a.getTourId() != null ? a.getTourId() : b.getTourId();
        if (to == HarvestRequestStatus.APPROVED && b.getStatus() == HarvestRequestStatus.PENDING) {
            return requestEvent(a, "HARVEST_REQUEST_APPROVED", b.getStatus(), to)
                    .text("Demande validée", "Demande du verger " + orchard + " validée.")
                    .notifyRoles(CM);
        }
        if (to == HarvestRequestStatus.CANCELLED) {
            boolean byFarmer = Role.FARMER.name().equals(actorRole);
            BusinessEvent event = requestEvent(a, byFarmer ? "HARVEST_REQUEST_CANCELLED" : "HARVEST_REQUEST_REJECTED",
                    b.getStatus(), to)
                    .text(byFarmer ? "Demande annulée par l'agriculteur" : "Demande refusée",
                            "Demande du verger " + orchard + (byFarmer ? " annulée par l'agriculteur"
                                    + (tourId != null ? " (retirée de sa tournée)" : "") : " refusée")
                                    + (!byFarmer && a.getRejectionReason() != null ? ". Motif : " + a.getRejectionReason() : "")
                                    + ".")
                    .reason(byFarmer ? null : a.getRejectionReason())
                    .notifyRoles(CM);
            // Annulation d'une récolte déjà planifiée : la logistique libère les ressources (le chef d'équipe est
            // prévenu par le service des demandes tant que sa tournée est planifiée).
            if (byFarmer && tourId != null) event.notifyRoles(Role.LOGISTICS_MANAGER);
            return event;
        }
        String type = switch (to) {
            case SCHEDULED -> "HARVEST_REQUEST_SCHEDULED";
            case APPROVED -> "HARVEST_REQUEST_UNSCHEDULED";
            case COMPLETED -> "HARVEST_REQUEST_COMPLETED";
            default -> "HARVEST_REQUEST_STATUS_CHANGED";
        };
        String text = switch (to) {
            case SCHEDULED -> " planifiée dans la tournée du " + day(a.getScheduledDate()) + ".";
            case APPROVED -> " retirée de sa tournée : à replanifier.";
            case COMPLETED -> " : récolte terminée.";
            default -> " : " + requestStatus(b.getStatus()) + " → " + requestStatus(to) + ".";
        };
        return requestEvent(a, type, b.getStatus(), to)
                .text("Demande " + requestStatus(to).toLowerCase(Locale.FRENCH), "Demande du verger " + orchard + text)
                .derivedFromTour(tourId)
                .notifyRoles(CM);
    }

    private List<String> requestDataChanges(HarvestRequest b, HarvestRequest a) {
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(b.getOrchardId(), a.getOrchardId())) {
            changes.add("verger " + nz(b.getOrchardName()) + " → " + nz(a.getOrchardName()));
        }
        if (!Objects.equals(b.getPreferredDate(), a.getPreferredDate())) {
            changes.add("date souhaitée " + (b.getPreferredDate() == null ? "—" : DAY.format(b.getPreferredDate()))
                    + " → " + (a.getPreferredDate() == null ? "—" : DAY.format(a.getPreferredDate())));
        }
        if (!Objects.equals(b.getPreferredHour(), a.getPreferredHour())) {
            changes.add("créneau " + hour(b.getPreferredHour()) + " → " + hour(a.getPreferredHour()));
        }
        if (!Objects.equals(b.getEstimatedQuantityKg(), a.getEstimatedQuantityKg())) {
            changes.add("quantité " + kgOrDash(b.getEstimatedQuantityKg()) + " → " + kgOrDash(a.getEstimatedQuantityKg()));
        }
        if (b.getRequestType() != a.getRequestType()) {
            changes.add("type " + requestType(b.getRequestType()) + " → " + requestType(a.getRequestType()));
        }
        if (!Objects.equals(b.getUrgencyReason(), a.getUrgencyReason())) changes.add("motif d'urgence mis à jour");
        if (!Objects.equals(b.getNotes(), a.getNotes())) changes.add("notes mises à jour");
        return changes;
    }

    private BusinessEvent requestEvent(HarvestRequest r, String type, Object from, Object to) {
        UUID requestId = r.getKey().getId();
        return BusinessEvent.of(BusinessEntityType.HARVEST_REQUEST, requestId, type)
                .transition(from, to)
                .related(r.getOrchardId(), r.getTourId())
                .meta("farmerId", r.getKey().getFarmerId())
                .meta("orchard", r.getOrchardName());
    }

    // =====================================================================================  vergers

    public void orchardSaved(Orchard before, Orchard after) {
        if (!isTracking() || (before == null && after == null)) return;
        safely("verger", () -> {
            BusinessEvent event = diffOrchard(before, after);
            if (event != null) publisher.publish(event);
        });
    }

    BusinessEvent diffOrchard(Orchard b, Orchard a) {
        Orchard ref = a != null ? a : b;
        String name = "« " + nz(ref.getName()) + " » (" + nz(ref.getFarmerName()) + ")";
        if (b == null) {
            return orchardEvent(a, "ORCHARD_CREATED", null, a.getOrchardStatus())
                    .text("Nouveau verger", "Verger " + name + " ajouté : " + nz(a.getOliveTreeCount())
                            + " oliviers, " + nz(a.getOliveVarieties()) + ".");
        }
        if (a == null) {
            return orchardEvent(b, "ORCHARD_DELETED", b.getOrchardStatus(), null)
                    .text("Verger supprimé", "Verger " + name + " supprimé par l'agriculteur.");
        }
        if (b.getMaturityStatus() != a.getMaturityStatus()) {
            String to = String.valueOf(a.getMaturityStatus());
            boolean ready = "OPTIMAL".equals(to) || "URGENT".equals(to);
            // Maturité optimale ou urgente : le responsable de collecte doit planifier rapidement.
            return orchardEvent(a, "ORCHARD_MATURITY_CHANGED", b.getMaturityStatus(), a.getMaturityStatus())
                    .text(ready ? "Maturité optimale signalée" : "Maturité du verger modifiée", "Verger " + name
                            + " : maturité " + maturity(b.getMaturityStatus()) + " → " + maturity(a.getMaturityStatus()) + ".")
                    .priority(ready ? NotificationPriority.HIGH : null)
                    .notifyUsers(a.getKey().getFarmerId());
        }
        if (b.getOrchardStatus() != a.getOrchardStatus()) {
            // L'agriculteur est prévenu quand un autre acteur change l'état de son verger (jamais de sa propre action).
            return orchardEvent(a, "ORCHARD_STATUS_CHANGED", b.getOrchardStatus(), a.getOrchardStatus())
                    .text("État du verger modifié", "Verger " + name + " : " + b.getOrchardStatus() + " → "
                            + a.getOrchardStatus() + ".")
                    .notifyUsers(a.getKey().getFarmerId());
        }
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(b.getName(), a.getName())) changes.add("nom");
        if (!Objects.equals(b.getOliveTreeCount(), a.getOliveTreeCount())) {
            changes.add("oliviers " + nz(b.getOliveTreeCount()) + " → " + nz(a.getOliveTreeCount()));
        }
        if (!Objects.equals(b.getOliveVarieties(), a.getOliveVarieties())) changes.add("variétés " + nz(a.getOliveVarieties()));
        if (!sameDecimal(b.getArea(), a.getArea())) changes.add("surface " + nz(a.getArea()) + " ha");
        if (!Objects.equals(b.getLatitude(), a.getLatitude()) || !Objects.equals(b.getLongitude(), a.getLongitude())
                || !Objects.equals(b.getAddress(), a.getAddress())) {
            changes.add("localisation");
        }
        if (changes.isEmpty()) return null;
        return orchardEvent(a, "ORCHARD_UPDATED", a.getOrchardStatus(), a.getOrchardStatus())
                .text("Verger modifié", "Verger " + name + " modifié : " + String.join(" ; ", changes) + ".");
    }

    /** Alerte terrain issue d'un diagnostic (maladie ou ravageur détecté). */
    public void orchardAlert(Orchard orchard, UUID diagnosisId, String diseaseName, Double confidence) {
        if (!isTracking()) return;
        safely("alerte verger", () -> publisher.publish(orchardEvent(orchard, "ORCHARD_ALERT", null, "DETECTED")
                .text("Alerte terrain : " + nz(diseaseName), "Nouvelle alerte terrain (" + nz(diseaseName)
                        + (confidence != null ? ", confiance " + Math.round(confidence * 100) + " %" : "")
                        + ") signalée par " + nz(orchard.getFarmerName()) + " sur le verger « " + nz(orchard.getName())
                        + " ».")
                .reference(diagnosisId)
                .related(diagnosisId)));
    }

    private BusinessEvent orchardEvent(Orchard o, String type, Object from, Object to) {
        return BusinessEvent.of(BusinessEntityType.ORCHARD, o.getKey().getId(), type)
                .transition(from, to)
                .meta("farmerId", o.getKey().getFarmerId())
                .notifyRoles(CM);
    }

    // =====================================================================================  incidents

    public void incidentSaved(Incident before, Incident after) {
        if (after == null || !isTracking()) return;
        safely("incident", () -> {
            BusinessEvent event = diffIncident(before, after);
            if (event != null) publisher.publish(event);
        });
    }

    BusinessEvent diffIncident(Incident b, Incident a) {
        String subject = "Incident « " + nz(a.getType()) + " » — tournée du " + day(a.getTourDate())
                + (a.getOrchardName() != null ? ", verger " + a.getOrchardName() : "");
        boolean logistics = concernsLogistics(a.getType());
        if (b == null) {
            BusinessEvent created = incidentEvent(a, "INCIDENT_REPORTED", null, a.getStatus())
                    .text("Incident terrain : " + nz(a.getType()), subject + " · priorité " + priority(a.getPriority())
                            + " · signalé par " + nz(a.getReportedByName()) + " — " + nz(a.getDescription()))
                    .priority(notificationPriority(a.getPriority()))
                    .notifyRoles(CM, Role.MILL_MANAGER)
                    .notifyUsers(a.getAssigneeId());
            if (logistics) created.notifyRoles(Role.LOGISTICS_MANAGER);
            return created;
        }
        List<String> changes = new ArrayList<>();
        if (b.getStatus() != a.getStatus()) changes.add("statut " + incidentStatus(b.getStatus()) + " → " + incidentStatus(a.getStatus()));
        if (b.getPriority() != a.getPriority()) changes.add("priorité " + priority(b.getPriority()) + " → " + priority(a.getPriority()));
        if (!Objects.equals(b.getAssigneeId(), a.getAssigneeId())) changes.add("pris en charge par " + nz(a.getAssigneeName()));
        if (!Objects.equals(b.getResolutionNote(), a.getResolutionNote()) && a.getResolutionNote() != null) {
            changes.add("note : " + a.getResolutionNote());
        }
        if (!Objects.equals(b.getDescription(), a.getDescription())) changes.add("description mise à jour");
        if (changes.isEmpty()) return null;

        String type;
        boolean wasDone = b.getStatus() == IncidentStatus.RESOLVED || b.getStatus() == IncidentStatus.CLOSED;
        if (b.getStatus() != a.getStatus()) {
            type = switch (a.getStatus()) {
                case RESOLVED -> "INCIDENT_RESOLVED";
                case CLOSED -> "INCIDENT_CLOSED";
                // Retour d'un incident résolu ou clôturé vers « ouvert » / « pris en charge » : notification BACKWARD.
                default -> wasDone ? "INCIDENT_REOPENED" : "INCIDENT_STATUS_CHANGED";
            };
        } else if (!Objects.equals(b.getAssigneeId(), a.getAssigneeId())) {
            type = "INCIDENT_ASSIGNED";
        } else if (b.getPriority() != a.getPriority()) {
            type = "INCIDENT_PRIORITY_CHANGED";
        } else {
            type = "INCIDENT_UPDATED";
        }
        BusinessEvent event = incidentEvent(a, type, b.getStatus(), a.getStatus())
                .text("INCIDENT_REOPENED".equals(type) ? "Incident rouvert"
                        : "Incident mis à jour : " + incidentStatus(a.getStatus()), subject + " · " + String.join(" ; ", changes) + ".")
                .notifyRoles(CM, Role.MILL_MANAGER)
                .notifyUsers(a.getReportedBy(), a.getFarmerId(), a.getAssigneeId());
        if (logistics) event.notifyRoles(Role.LOGISTICS_MANAGER);
        return event;
    }

    private BusinessEvent incidentEvent(Incident i, String type, Object from, Object to) {
        return BusinessEvent.of(BusinessEntityType.INCIDENT, i.id(), type)
                .transition(from, to)
                .related(i.getTourId(), i.getRequestId())
                .meta("tourId", i.getTourId())
                .meta("priority", i.getPriority());
    }

    /** Priorité de notification d'un nouvel incident, d'après sa priorité métier. */
    private static NotificationPriority notificationPriority(IncidentPriority p) {
        if (p == null) return null;
        return switch (p) {
            case HIGH -> NotificationPriority.URGENT;
            case MEDIUM -> NotificationPriority.HIGH;
            case LOW -> NotificationPriority.NORMAL;
        };
    }

    static boolean concernsLogistics(String incidentType) {
        String t = incidentType == null ? "" : incidentType.toLowerCase(Locale.FRENCH);
        return t.contains("équipement") || t.contains("panne") || t.contains("main-d") || t.contains("matériel");
    }

    // =====================================================================================  réceptions et pressoirs

    /** Données d'une réception au pressoir. */
    public record ReceiptInfo(UUID receiptId, UUID millId, String millName, UUID tourId, Instant tourDate,
                              String teamLeaderName, List<UUID> requestIds, double weightKg, ReceiptQuality quality,
                              Double acidityPercent, Double capacityBefore, Double capacityAfter, boolean tourClosed) { }

    public void receiptRecorded(ReceiptInfo r) {
        if (!isTracking()) return;
        safely("réception", () -> {
            String subject = r.tourId() != null
                    ? "Tournée du " + day(r.tourDate()) + " (" + nz(r.teamLeaderName()) + ")"
                    : "Livraison sans tournée";
            BusinessEvent event = BusinessEvent.of(BusinessEntityType.RECEIPT, r.receiptId(), "RECEIPT_RECORDED")
                    .transition(null, "RECEIVED")
                    .text("Réception au pressoir", subject + " réceptionnée au pressoir " + nz(r.millName()) + " : "
                            + kg(r.weightKg()) + (r.quality() != null ? ", qualité " + quality(r.quality()) : "")
                            + (r.acidityPercent() != null ? String.format(Locale.FRENCH, ", acidité %.2f %%", r.acidityPercent()) : "")
                            + (r.capacityAfter() != null ? " · capacité disponible " + kg(r.capacityBefore()) + " → " + kg(r.capacityAfter()) : "")
                            + (r.tourClosed() ? " · la tournée est clôturée." : "."))
                    .reference(r.tourId() != null ? r.tourId() : r.millId())
                    .related(r.millId(), r.tourId())
                    .related(r.requestIds() == null ? List.of() : r.requestIds())
                    .meta("tourId", r.tourId())
                    .meta("weightKg", Math.round(r.weightKg()))
                    .meta("quality", r.quality())
                    .meta("acidity", r.acidityPercent())
                    .meta("millId", r.millId())
                    .notifyRoles(CM, Role.MILL_MANAGER);
            publisher.publish(event);
        });
    }

    /** Contexte d'une réception de tournée (destinataires et libellés). */
    public record ReceiptContext(UUID tourId, Instant tourDate, UUID teamLeaderId, String teamLeaderName,
                                 List<UUID> farmerIds, List<UUID> requestIds, UUID millId, String millName) { }

    /** Correction, validation, refus ou clôture d'une réception (avant / après). */
    public void receiptChanged(ReceiptByTour before, ReceiptByTour after, ReceiptContext ctx) {
        if (!isTracking() || before == null || after == null) return;
        safely("réception", () -> {
            BusinessEvent event = diffReceipt(before, after, ctx);
            if (event != null) publisher.publish(event);
        });
    }

    BusinessEvent diffReceipt(ReceiptByTour b, ReceiptByTour a, ReceiptContext ctx) {
        String subject = "Réception de la tournée du " + day(ctx.tourDate()) + " (" + nz(ctx.teamLeaderName())
                + ") au pressoir " + nz(ctx.millName());
        List<String> changes = new ArrayList<>();
        if (b.getWeightKg() != a.getWeightKg()) changes.add("poids " + kg(b.getWeightKg()) + " → " + kg(a.getWeightKg()));
        if (b.getQuality() != a.getQuality()) {
            changes.add("qualité " + (b.getQuality() == null ? "—" : quality(b.getQuality())) + " → "
                    + (a.getQuality() == null ? "—" : quality(a.getQuality())));
        }
        if (!Objects.equals(b.getAcidityPercent(), a.getAcidityPercent())) {
            changes.add("acidité " + nz(b.getAcidityPercent()) + " % → " + nz(a.getAcidityPercent()) + " %");
        }
        if (!Objects.equals(b.getNotes(), a.getNotes())) changes.add("commentaire mis à jour");

        String type;
        String title;
        if (b.effectiveStatus() != a.effectiveStatus()) {
            switch (a.effectiveStatus()) {
                case VALIDATED -> { type = "RECEIPT_VALIDATED"; title = "Réception validée"; }
                case REFUSED -> {
                    type = "RECEIPT_REFUSED";
                    title = "Réception refusée";
                    changes.add(0, "motif : " + nz(a.getStatusReason()));
                }
                case CLOSED -> { type = "RECEIPT_CLOSED"; title = "Réception clôturée"; }
                default -> { type = "RECEIPT_STATUS_CHANGED"; title = "Statut de réception modifié"; }
            }
            changes.add(0, receiptStatus(b.effectiveStatus()) + " → " + receiptStatus(a.effectiveStatus()));
        } else if (!changes.isEmpty()) {
            type = "RECEIPT_UPDATED";
            title = "Réception corrigée";
        } else {
            return null;
        }
        return BusinessEvent.of(BusinessEntityType.RECEIPT, a.getKey().getReceiptId(), type)
                .transition(b.effectiveStatus(), a.effectiveStatus())
                .text(title, subject + " : " + String.join(" ; ", changes) + ".")
                .reason("RECEIPT_REFUSED".equals(type) ? a.getStatusReason() : null)
                .reference(ctx.tourId())
                .related(ctx.tourId(), ctx.millId())
                .related(ctx.requestIds() == null ? List.of() : ctx.requestIds())
                .meta("tourId", ctx.tourId())
                .meta("millId", ctx.millId())
                .meta("weightKg", Math.round(a.getWeightKg()))
                .notifyRoles(CM, Role.MILL_MANAGER)
                .notifyUsers(ctx.teamLeaderId())
                .notifyUsers(ctx.farmerIds() == null ? new UUID[0] : ctx.farmerIds().toArray(new UUID[0]));
    }

    private static String receiptStatus(oliveconnectBE.entities.enums.ReceiptStatus s) {
        return switch (s) {
            case RECEIVED -> "Réceptionnée";
            case VALIDATED -> "Validée";
            case REFUSED -> "Refusée";
            case CLOSED -> "Clôturée";
        };
    }

    public void millSaved(Mill before, Mill after) {
        if (!isTracking() || before == null || after == null) return;
        safely("pressoir", () -> {
            List<String> changes = new ArrayList<>();
            String type = "MILL_UPDATED";
            if (before.getAvailableCapacityKg() != after.getAvailableCapacityKg()
                    || before.getDailyCapacityKg() != after.getDailyCapacityKg()) {
                type = "MILL_CAPACITY_UPDATED";
                changes.add("capacité disponible " + kg(before.getAvailableCapacityKg()) + " → " + kg(after.getAvailableCapacityKg())
                        + " (journalière " + kg(after.getDailyCapacityKg()) + ")");
            }
            if (before.isActive() != after.isActive()) {
                type = "MILL_STATUS_CHANGED";
                changes.add(after.isActive() ? "remis en service" : "mis hors service");
            }
            if (!Objects.equals(before.getName(), after.getName()) || !Objects.equals(before.getLocation(), after.getLocation())) {
                changes.add("informations mises à jour");
            }
            if (changes.isEmpty()) return;
            // Pressoir mis hors service : retour vers le responsable de collecte, qui doit réorienter les livraisons.
            boolean wentOffline = before.isActive() && !after.isActive();
            publisher.publish(BusinessEvent.of(BusinessEntityType.MILL, after.getId(), type)
                    .transition(before.isActive() ? "ACTIVE" : "INACTIVE", after.isActive() ? "ACTIVE" : "INACTIVE")
                    .text("Pressoir mis à jour", "Pressoir « " + nz(after.getName()) + " » : " + String.join(" ; ", changes) + ".")
                    .direction(wentOffline ? NotificationDirection.BACKWARD : null)
                    .priority(wentOffline ? NotificationPriority.HIGH : null)
                    .notifyRoles(CM, Role.MILL_MANAGER));
        });
    }

    // =====================================================================================  ressources

    public void resourceSaved(Resource before, Resource after) {
        if (!isTracking() || (before == null && after == null)) return;
        safely("ressource", () -> {
            BusinessEvent event = diffResource(before, after);
            if (event != null) publisher.publish(event);
        });
    }

    BusinessEvent diffResource(Resource b, Resource a) {
        Resource ref = a != null ? a : b;
        String name = category(ref.category()) + " « " + nz(ref.getNameOrMatricule()) + " »";
        BusinessEvent event;
        if (b == null) {
            event = resourceEvent(a, "RESOURCE_CREATED", null, a.getStatus()).text("Ressource créée", name + " ajoutée.");
        } else if (a == null) {
            event = resourceEvent(b, "RESOURCE_DELETED", b.getStatus(), null).text("Ressource supprimée", name + " supprimée.");
        } else if (!Objects.equals(b.getStatus(), a.getStatus())) {
            String type = Resource.STATUS_AVAILABLE.equals(a.getStatus()) ? "RESOURCE_AVAILABLE"
                    : Resource.STATUS_AVAILABLE.equals(b.getStatus()) ? "RESOURCE_UNAVAILABLE" : "RESOURCE_STATUS_CHANGED";
            event = resourceEvent(a, type, b.getStatus(), a.getStatus())
                    .text(Resource.STATUS_AVAILABLE.equals(a.getStatus()) ? "Ressource remise en service" : "Ressource indisponible",
                            name + " : " + resourceStatus(b.getStatus()) + " → " + resourceStatus(a.getStatus()) + ".");
        } else if (!Objects.equals(b.getNameOrMatricule(), a.getNameOrMatricule())
                || !Objects.equals(b.getAttributes(), a.getAttributes())) {
            event = resourceEvent(a, "RESOURCE_UPDATED", a.getStatus(), a.getStatus())
                    .text("Ressource modifiée", name + " : informations mises à jour.");
        } else {
            return null;
        }
        // Un pressoir « ressource » est la copie d'une fiche pressoir : c'est l'événement MILL_* qui notifie.
        if (ref.category() == ResourceCategory.PRESSOIR) return event;
        // Le responsable de collecte n'est prévenu que si la ressource sert une tournée planifiée ou en cours.
        List<TourAll> affected = activeToursUsing(ref);
        if (!affected.isEmpty() && !"RESOURCE_CREATED".equals(event.getEventType())) {
            String tours = affected.stream()
                    .map(t -> "tournée du " + dayTime(t.getKey().getScheduledDate()) + " (" + nz(t.getTeamLeaderName())
                            + ", " + tourStatus(t.getStatus()).toLowerCase(Locale.FRENCH) + ")")
                    .collect(Collectors.joining(", "));
            event.text(event.getTitle() + " — tournée impactée", event.getDescription() + " Affectée à : " + tours + ".")
                    .reference(affected.get(0).getKey().getTourId())
                    .related(affected.stream().map(t -> t.getKey().getTourId()).toList())
                    .notifyRoles(CM);
            // Ressource devenue indisponible alors qu'une tournée l'utilise : la logistique doit la remplacer.
            if ("RESOURCE_UNAVAILABLE".equals(event.getEventType())) event.notifyRoles(Role.LOGISTICS_MANAGER);
        }
        return event;
    }

    private List<TourAll> activeToursUsing(Resource resource) {
        try {
            UUID id = resource.resourceId();
            return toursAll.findByScope("ALL").stream()
                    .filter(t -> t.getStatus() == TourStatus.PLANNED || t.getStatus() == TourStatus.IN_PROGRESS)
                    .filter(t -> resource.category() == ResourceCategory.PRESSOIR
                            ? id.equals(t.getPressoirId())
                            : t.getAssignedResources() != null && t.getAssignedResources().stream()
                                    .anyMatch(s -> id.equals(s.getResourceId())))
                    .toList();
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private BusinessEvent resourceEvent(Resource r, String type, Object from, Object to) {
        return BusinessEvent.of(BusinessEntityType.RESOURCE, r.resourceId(), type)
                .transition(from, to)
                .meta("category", r.category());
    }

    // =====================================================================================  utilitaires

    private void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            // Le suivi ne doit jamais faire échouer l'action métier.
            log.error("Suivi des changements ({}) impossible.", what, ex);
        }
    }

    private long countIncidents(UUID tourId) {
        try {
            return incidents.findByScope(Incident.SCOPE).stream().filter(i -> tourId.equals(i.getTourId())).count();
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    private double receivedKg(UUID tourId) {
        try {
            return receiptsByTour.findByTour(tourId).stream().mapToDouble(ReceiptByTour::getWeightKg).sum();
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    private static List<TourStop> stops(Tour t) {
        return t.getStops() == null ? List.of() : t.getStops();
    }

    private static Map<UUID, TourStop> stopsById(Tour t) {
        Map<UUID, TourStop> map = new LinkedHashMap<>();
        for (TourStop stop : stops(t)) map.put(stop.getRequestId(), stop);
        return map;
    }

    private static Set<UUID> resourceIds(Tour t) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (t.getAssignedResources() != null) t.getAssignedResources().forEach(r -> ids.add(r.getResourceId()));
        return ids;
    }

    private static int resourceCount(Tour t) {
        return t.getAssignedResources() == null ? 0 : t.getAssignedResources().size();
    }

    private static String resourceNames(Tour t) {
        if (t.getAssignedResources() == null || t.getAssignedResources().isEmpty()) return "aucune";
        return t.getAssignedResources().stream().map(ResourceSnapshot::getNameOrMatricule).filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
    }

    private static double estimatedKg(Tour t) {
        return stops(t).stream().mapToDouble(s -> s.getEstimatedQuantity() == null ? 0 : s.getEstimatedQuantity()).sum();
    }

    private static double harvestedKg(Tour t) {
        return stops(t).stream().mapToDouble(s -> s.getHarvestedQuantity() == null ? 0 : s.getHarvestedQuantity()).sum();
    }

    private static String label(Tour t) {
        return "Tournée du " + dayTime(t.getScheduledDate()) + " (" + nz(t.getTeamLeaderName()) + ")";
    }

    private static String pressoir(Tour t) {
        return t.getPressoirName() == null ? "" : ", pressoir " + t.getPressoirName();
    }

    static String day(Instant instant) {
        return instant == null ? "—" : DAY.format(instant.atZone(ResourceTime.ZONE));
    }

    static String dayTime(Instant instant) {
        return instant == null ? "—" : DAY_TIME.format(instant.atZone(ResourceTime.ZONE));
    }

    static String kg(double value) {
        return String.format(Locale.FRENCH, "%,.0f kg", value);
    }

    private static String kgOrDash(Number value) {
        return value == null ? "—" : kg(value.doubleValue());
    }

    private static String hour(Integer h) {
        return h == null ? "—" : h + "h";
    }

    private static String shortId(UUID id) {
        return id == null ? "—" : id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    /** Égalité numérique : 1.0 et 1.00 sont la même surface (BigDecimal.equals compare aussi l'échelle, S9351). */
    static boolean sameDecimal(BigDecimal x, BigDecimal y) {
        if (x == null || y == null) return x == y;
        return x.compareTo(y) == 0;
    }

    private static String nz(Object value) {
        return value == null ? "—" : value.toString();
    }

    private static String tourStatus(TourStatus s) {
        if (s == null) return "aucune";
        return switch (s) {
            case PLANNED -> "Planifiée";
            case IN_PROGRESS -> "En cours";
            case COMPLETED -> "Terminée";
            case CANCELLED -> "Annulée";
        };
    }

    private static String requestStatus(HarvestRequestStatus s) {
        return switch (s) {
            case PENDING -> "En attente";
            case APPROVED -> "Validée";
            case SCHEDULED -> "Planifiée";
            case CANCELLED -> "Annulée";
            case COMPLETED -> "Terminée";
        };
    }

    private static String requestType(HarvestRequestType t) {
        return t == HarvestRequestType.URGENT ? "urgente" : "planifiée";
    }

    private static String incidentStatus(IncidentStatus s) {
        if (s == null) return "—";
        return switch (s) {
            case OPEN -> "Ouvert";
            case IN_PROGRESS -> "Pris en charge";
            case RESOLVED -> "Résolu";
            case CLOSED -> "Clôturé";
        };
    }

    private static String priority(IncidentPriority p) {
        if (p == null) return "—";
        return switch (p) {
            case LOW -> "basse";
            case MEDIUM -> "moyenne";
            case HIGH -> "haute";
        };
    }

    private static String quality(ReceiptQuality q) {
        return switch (q) {
            case EXCELLENT -> "excellente";
            case GOOD -> "bonne";
            case AVERAGE -> "moyenne";
            case POOR -> "faible";
        };
    }

    private static String maturity(Object m) {
        if (m == null) return "—";
        return switch (m.toString()) {
            case "NOT_READY" -> "pas prête";
            case "OPTIMAL" -> "optimale";
            case "URGENT" -> "urgente";
            default -> "inconnue";
        };
    }

    private static String category(ResourceCategory c) {
        if (c == null) return "Ressource";
        return switch (c) {
            case TRACTOR -> "Tracteur";
            case BENNE -> "Benne";
            case WORKER -> "Ouvrier";
            case EQUIPMENT -> "Équipement";
            case PRESSOIR -> "Pressoir";
        };
    }

    private static String resourceStatus(String status) {
        if (status == null) return "—";
        return switch (status) {
            case Resource.STATUS_AVAILABLE -> "disponible";
            case Resource.STATUS_IN_TOUR -> "en tournée";
            case Resource.STATUS_MAINTENANCE -> "en maintenance";
            case Resource.STATUS_UNAVAILABLE -> "indisponible";
            default -> status.toLowerCase(Locale.FRENCH);
        };
    }
}
