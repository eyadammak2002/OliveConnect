package oliveconnectBE.service.impl;

import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dto.FarmerDashboardResponse;
import oliveconnectBE.dto.OrchardSummaryResponse;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;
import oliveconnectBE.service.interfaces.FarmerDashboardService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class FarmerDashboardServiceImpl implements FarmerDashboardService {

    private final OrchardRepository orchardRepository;

    public FarmerDashboardServiceImpl(OrchardRepository orchardRepository) {
        this.orchardRepository = orchardRepository;
    }

    @Override
    public FarmerDashboardResponse findForFarmer(UUID farmerId) {
        List<Orchard> orchards = orchardRepository.findByFarmerId(farmerId);

        BigDecimal totalArea = orchards.stream()
                .map(Orchard::getArea)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int oliveTreeCount = orchards.stream()
                .map(Orchard::getOliveTreeCount)
                .mapToInt(value -> value == null ? 0 : value)
                .sum();

        List<OrchardSummaryResponse> summaries = orchards.stream()
                .map(orchard -> new OrchardSummaryResponse(
                        orchard.getKey().getId(),
                        orchard.getName(),
                        orchard.getGovernorate(),
                        orchard.getDelegation(),
                        orchard.getArea(),
                        orchard.getOliveTreeCount(),
                        orchard.getOrchardStatus(),
                        orchard.getMaturityStatus()))
                .toList();

        return new FarmerDashboardResponse(
                orchards.size(),
                (int) orchards.stream().filter(orchard ->
                        orchard.getOrchardStatus() == OrchardStatus.ACTIVE).count(),
                (int) orchards.stream().filter(orchard ->
                        orchard.getOrchardStatus() == OrchardStatus.HARVESTING).count(),
                (int) orchards.stream().filter(orchard ->
                        orchard.getMaturityStatus() == MaturityStatus.URGENT).count(),
                (int) orchards.stream().filter(orchard ->
                        orchard.getMaturityStatus() == MaturityStatus.OPTIMAL).count(),
                oliveTreeCount,
                totalArea,
                summaries);
    }
}
