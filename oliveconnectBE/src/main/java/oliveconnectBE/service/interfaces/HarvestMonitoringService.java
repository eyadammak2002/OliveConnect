package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.HarvestMonitoringDtos.Granularity;
import oliveconnectBE.dto.HarvestMonitoringDtos.HarvestMonitoringResponse;

import java.time.LocalDate;

public interface HarvestMonitoringService {

    /**
     * Suivi des récoltes entre deux dates locales incluses.
     * Sans dates : saison oléicole en cours ; sans granularité : choisie selon la durée.
     */
    HarvestMonitoringResponse monitoring(LocalDate from, LocalDate to, Granularity granularity);
}
