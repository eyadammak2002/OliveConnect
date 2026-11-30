package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.CollectionSupervisionDtos.CollectionSupervisionResponse;

public interface CollectionSupervisionService {

    /**
     * Supervision des collectes sur les {@code days} derniers jours (aujourd'hui inclus), complétée par
     * les collectes planifiées des prochains jours pour la carte et les indicateurs.
     */
    CollectionSupervisionResponse supervision(int days);
}
