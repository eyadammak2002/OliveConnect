package oliveconnectBE.service.impl;

import oliveconnectBE.dao.HarvestRequestRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.OrchardMapDTO;
import oliveconnectBE.dto.OrchardMapStatisticsDTO;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.OrchardMapService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrchardMapServiceImpl implements OrchardMapService {

    private static final Set<String> OPERATIONAL_ROLES = Set.of(
            Role.ADMIN.name(),
            Role.COLLECTION_MANAGER.name(),
            Role.TEAM_LEADER.name(),
            Role.LOGISTICS_MANAGER.name(),
            Role.MILL_MANAGER.name());

    private final OrchardRepository orchardRepository;
    private final HarvestRequestRepository harvestRequestRepository;
    private final UserRepository userRepository;

    public OrchardMapServiceImpl(OrchardRepository orchardRepository,
                                 HarvestRequestRepository harvestRequestRepository,
                                 UserRepository userRepository) {
        this.orchardRepository = orchardRepository;
        this.harvestRequestRepository = harvestRequestRepository;
        this.userRepository = userRepository;
    }

    @Override
    public List<OrchardMapDTO> findMap(UUID userId, String role) {
        authorize(role);
        List<Orchard> orchards = Role.FARMER.name().equals(role)
                ? orchardRepository.findByFarmerId(userId)
                : orchardRepository.findAll();
        return toMapDtos(orchards);
    }

    @Override
    public OrchardMapDTO findById(UUID userId, String role, UUID orchardId) {
        return findMap(userId, role).stream()
                .filter(orchard -> orchard.id().equals(orchardId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Oliveraie introuvable."));
    }

    @Override
    public OrchardMapStatisticsDTO statistics(UUID userId, String role) {
        List<OrchardMapDTO> orchards = findMap(userId, role);
        return new OrchardMapStatisticsDTO(
                orchards.size(),
                orchards.stream().filter(orchard -> orchard.harvestStatus() == HarvestRequestStatus.PENDING).count(),
                orchards.stream().filter(orchard -> orchard.maturityStatus() == MaturityStatus.OPTIMAL).count(),
                orchards.stream().filter(OrchardMapDTO::urgentAlert).count());
    }

    @Override
    public List<OrchardMapDTO> search(
            UUID userId,
            String role,
            String query,
            UUID farmerId,
            String variety,
            MaturityStatus maturityStatus,
            HarvestRequestStatus harvestStatus,
            Boolean urgentAlert) {
        String normalizedQuery = normalize(query);
        String normalizedVariety = normalize(variety);
        return findMap(userId, role).stream()
                .filter(orchard -> farmerId == null || orchard.farmerId().equals(farmerId))
                .filter(orchard -> contains(orchard.oliveVarieties(), normalizedVariety))
                .filter(orchard -> maturityStatus == null || orchard.maturityStatus() == maturityStatus)
                .filter(orchard -> harvestStatus == null || orchard.harvestStatus() == harvestStatus)
                .filter(orchard -> urgentAlert == null || orchard.urgentAlert() == urgentAlert)
                .filter(orchard -> contains(orchard.orchardName(), normalizedQuery)
                        || contains(orchard.farmerName(), normalizedQuery))
                .toList();
    }

    private void authorize(String role) {
        if (!OPERATIONAL_ROLES.contains(role) && !Role.FARMER.name().equals(role)) {
            throw new AccessDeniedException("Accès à la carte des oliveraies refusé.");
        }
    }

    private List<OrchardMapDTO> toMapDtos(List<Orchard> orchards) {
        Map<UUID, User> farmersById = userRepository.findAll().stream()
                .filter(user -> Role.FARMER.name().equals(user.getRole()))
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Set<UUID> farmerIds = orchards.stream()
                .map(orchard -> orchard.getKey().getFarmerId())
                .collect(Collectors.toSet());
        Map<UUID, List<HarvestRequest>> requestsByFarmer = farmerIds.stream()
                .collect(Collectors.toMap(Function.identity(), harvestRequestRepository::findByFarmerId));
        Map<OrchardRequestKey, HarvestRequest> latestRequestByOrchard = requestsByFarmer.values().stream()
                .flatMap(List::stream)
                .collect(Collectors.toMap(
                        request -> new OrchardRequestKey(request.getKey().getFarmerId(), request.getOrchardId()),
                        Function.identity(),
                        (first, second) -> updatedAt(first).compareTo(updatedAt(second)) >= 0 ? first : second));

        return orchards.stream()
                .sorted(Comparator.comparing(Orchard::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(orchard -> {
                    UUID ownerId = orchard.getKey().getFarmerId();
                    HarvestRequest request = latestRequestByOrchard.get(
                            new OrchardRequestKey(ownerId, orchard.getKey().getId()));
                    boolean urgentMaturity = orchard.getMaturityStatus() == MaturityStatus.URGENT;
                    boolean urgentHarvest = request != null
                            && request.getRequestType() == HarvestRequestType.URGENT;
                    boolean urgent = urgentMaturity || urgentHarvest;
                    List<String> alerts = new ArrayList<>();
                    if (urgentMaturity) alerts.add("Maturité urgente à vérifier");
                    if (urgentHarvest) alerts.add("Demande de récolte urgente");
                    return new OrchardMapDTO(
                            orchard.getKey().getId(),
                            ownerId,
                            orchard.getName(),
                            farmersById.containsKey(ownerId) ? farmersById.get(ownerId).getFullName() : "Agriculteur",
                            orchard.getArea(),
                            orchard.getOliveVarieties(),
                            orchard.getMaturityStatus(),
                            orchard.getOrchardStatus(),
                            request == null ? null : request.getStatus(),
                            orchard.getLatitude(),
                            orchard.getLongitude(),
                            urgent,
                            List.copyOf(alerts));
                })
                .toList();
    }

    private Long updatedAt(HarvestRequest request) {
        if (request.getUpdatedAt() != null) return request.getUpdatedAt().toEpochMilli();
        return request.getCreatedAt() == null ? 0L : request.getCreatedAt().toEpochMilli();
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean contains(String value, String normalizedQuery) {
        return normalizedQuery == null
                || value != null && value.trim().toLowerCase(Locale.ROOT).contains(normalizedQuery);
    }

    private record OrchardRequestKey(UUID farmerId, UUID orchardId) {
    }
}
