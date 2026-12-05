package oliveconnectBE.events;

import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.service.impl.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Émet les événements d'une action : déduplication, historisation, puis notifications.
 * <p>Règles anti-doublon (une action = une information par destinataire) :
 * <ul>
 *   <li>un même événement sur un même objet n'est gardé qu'une fois (le dernier état) ;</li>
 *   <li>les événements d'une demande dérivés d'une tournée (planification, démarrage, clôture) sont historisés
 *       mais pas notifiés quand la tournée a elle-même un événement dans la même action ;</li>
 *   <li>la clôture d'une tournée par la réception au pressoir n'est notifiée au responsable de collecte
 *       que par l'événement de réception (qui mentionne la clôture) ;</li>
 *   <li>le retrait d'un verger d'une tournée suite à l'annulation de la demande n'est notifié qu'une fois.</li>
 * </ul>
 */
@Component
public class BusinessEventDispatcher {

    private static final Logger log = LoggerFactory.getLogger(BusinessEventDispatcher.class);

    private final BusinessEventStore store;
    private final NotificationService notifications;

    public BusinessEventDispatcher(BusinessEventStore store, NotificationService notifications) {
        this.store = store;
        this.notifications = notifications;
    }

    public void dispatch(List<BusinessEvent> events) {
        for (BusinessEvent event : deduplicate(events)) {
            try {
                store.save(event);
            } catch (RuntimeException ex) {
                log.error("Événement métier {} non historisé ({} {}).", event.getEventType(),
                        event.getEntityType(), event.getEntityId(), ex);
            }
            if (event.isSilenced()) continue;
            String entityType = event.getEntityType().name();
            // Auteur, transition avant → après et motif de l'événement accompagnent chaque notification.
            NotificationDetails details = event.notificationDetails();
            if (!event.getNotifyRoles().isEmpty()) {
                notifications.notifyRoles(event.getNotifyRoles(), event.getTitle(), event.getDescription(),
                        event.getEventType(), event.getReferenceId(), entityType, event.getEntityId(), details);
            }
            for (UUID user : event.getNotifyUsers()) {
                notifications.notifyUser(user, event.getTitle(), event.getDescription(), event.getEventType(),
                        event.getReferenceId(), entityType, event.getEntityId(), details);
            }
        }
    }

    List<BusinessEvent> deduplicate(List<BusinessEvent> events) {
        Map<String, BusinessEvent> unique = new LinkedHashMap<>();
        for (BusinessEvent event : events) {
            unique.remove(event.dedupeKey());
            unique.put(event.dedupeKey(), event);
        }
        List<BusinessEvent> result = new ArrayList<>(unique.values());

        Set<UUID> toursWithEvent = new HashSet<>();
        Set<UUID> receivedTours = new HashSet<>();
        Set<UUID> cancelledRequests = new HashSet<>();
        for (BusinessEvent event : result) {
            if (event.getEntityType() == BusinessEntityType.TOUR) toursWithEvent.add(event.getEntityId());
            if (event.getEntityType() == BusinessEntityType.ORCHARD && event.getMetadata().containsKey("tourId")) {
                toursWithEvent.add(UUID.fromString(event.getMetadata().get("tourId")));
            }
            if ("RECEIPT_RECORDED".equals(event.getEventType()) && event.getMetadata().containsKey("tourId")) {
                receivedTours.add(UUID.fromString(event.getMetadata().get("tourId")));
            }
            if ("HARVEST_REQUEST_CANCELLED".equals(event.getEventType())) cancelledRequests.add(event.getEntityId());
        }
        for (BusinessEvent event : result) {
            if (event.getDerivedFromTourId() != null && toursWithEvent.contains(event.getDerivedFromTourId())) {
                event.silence();
            }
            if ("TOUR_COMPLETED".equals(event.getEventType()) && receivedTours.contains(event.getEntityId())) {
                event.getNotifyRoles().remove(Role.COLLECTION_MANAGER);
            }
            String removedOnly = event.getMetadata().get("onlyRemovedRequests");
            if ("TOUR_UPDATED".equals(event.getEventType()) && removedOnly != null
                    && cancelledRequests.containsAll(parseIds(removedOnly))) {
                event.silence();
            }
        }
        return result;
    }

    private static Set<UUID> parseIds(String csv) {
        Set<UUID> ids = new HashSet<>();
        for (String part : csv.split(",")) {
            if (!part.isBlank()) ids.add(UUID.fromString(part.trim()));
        }
        return ids;
    }
}
