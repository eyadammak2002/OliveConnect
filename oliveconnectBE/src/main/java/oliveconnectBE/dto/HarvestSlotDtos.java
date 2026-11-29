package oliveconnectBE.dto;

import java.time.LocalDate;
import java.util.UUID;

/** Disponibilités des créneaux de récolte (journée de travail 08:00-17:00, créneaux d'1 h). */
public final class HarvestSlotDtos {
    private HarvestSlotDtos() { }

    /** Résumé d'une journée pour le calendrier : vert s'il reste au moins un créneau libre. */
    public record DayAvailability(LocalDate date, int freeSlots, int totalSlots, boolean available) { }

    /**
     * Un créneau d'une journée. Le détail de la demande n'est fourni que pour les demandes
     * de l'utilisateur (ou pour le responsable de collecte) ; sinon le créneau est seulement « réservé ».
     */
    public record DaySlot(int hour, String label, boolean free, boolean past, boolean mine,
                          UUID requestId, String orchardName) { }
}
