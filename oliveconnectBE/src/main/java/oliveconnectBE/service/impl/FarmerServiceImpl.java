package oliveconnectBE.service.impl;

import oliveconnectBE.dao.FarmerRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.RegistrationRequestRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.FarmerProfileRequest;
import oliveconnectBE.dto.FarmerProfileResponse;
import oliveconnectBE.entities.Farmer;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.RegistrationRequest;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.FarmerService;
import oliveconnectBE.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class FarmerServiceImpl implements FarmerService {

    private final FarmerRepository farmerRepository;
    private final RegistrationRequestRepository registrationRequestRepository;
    private final UserRepository userRepository;
    private final OrchardRepository orchardRepository;
    private final HarvestRequestService harvestRequestService;

    public FarmerServiceImpl(FarmerRepository farmerRepository,
                             RegistrationRequestRepository registrationRequestRepository,
                             UserRepository userRepository,
                             OrchardRepository orchardRepository,
                             HarvestRequestService harvestRequestService) {
        this.farmerRepository = farmerRepository;
        this.registrationRequestRepository = registrationRequestRepository;
        this.userRepository = userRepository;
        this.orchardRepository = orchardRepository;
        this.harvestRequestService = harvestRequestService;
    }

    @Override
    public FarmerProfileResponse findMine(UUID userId) {
        return findById(userId);
    }

    @Override
    @CacheEvict(cacheNames = CacheConfig.ADMIN_STATS, allEntries = true)
    public FarmerProfileResponse updateMine(UUID userId, FarmerProfileRequest request) {
        return update(userId, request);
    }

    @Override
    public List<FarmerProfileResponse> findAll() {
        return userRepository.findAll().stream()
                .filter(user -> Role.FARMER.name().equals(user.getRole()))
                .sorted(Comparator.comparing(User::getFullName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(user -> toResponse(user, loadProfile(user)))
                .toList();
    }

    @Override
    public FarmerProfileResponse findById(UUID farmerId) {
        User user = getFarmer(farmerId);
        return toResponse(user, loadProfile(user));
    }

    @Override
    @CacheEvict(cacheNames = CacheConfig.ADMIN_STATS, allEntries = true)
    public FarmerProfileResponse update(UUID farmerId, FarmerProfileRequest request) {
        User user = getFarmer(farmerId);
        Farmer farmer = farmerRepository.findById(farmerId)
                .orElseGet(() -> fromRegistrationDetails(user));
        farmer.setUserId(farmerId);
        farmer.setFirstName(request.firstName().trim());
        farmer.setLastName(request.lastName().trim());
        farmer.setPhone(request.phone().trim());
        farmer.setAgriculturalStatus(request.agriculturalStatus());
        farmer.setFarmName(request.farmName().trim());
        farmer.setGovernorate(request.governorate().trim());
        farmer.setDelegation(request.delegation().trim());
        farmer.setFarmAddress(request.farmAddress().trim());
        farmer.setTotalAreaHectares(request.totalAreaHectares());
        farmer.setOrchardCount(request.orchardCount());
        farmer.setOliveVarieties(request.oliveVarieties().trim());
        farmer.setOliveTreeCount(request.oliveTreeCount());
        farmer.setUpdatedAt(Instant.now());
        farmerRepository.save(farmer);

        String previousName = user.getFullName();
        user.setFullName(farmer.getFirstName() + " " + farmer.getLastName());
        userRepository.save(user);
        if (!user.getFullName().equals(previousName)) {
            refreshExtendedReferences(farmerId, user.getFullName());
        }
        return toResponse(user, farmer);
    }

    /** Le nom de l'agriculteur est dénormalisé (référence étendue) dans ses vergers et ses demandes. */
    private void refreshExtendedReferences(UUID farmerId, String fullName) {
        for (Orchard orchard : orchardRepository.findByFarmerId(farmerId)) {
            orchard.setFarmerName(fullName);
            orchardRepository.save(orchard);
        }
        harvestRequestService.refreshFarmerName(farmerId, fullName);
    }

    private User getFarmer(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Agriculteur introuvable."));
        if (!Role.FARMER.name().equals(user.getRole())) {
            throw new ResourceNotFoundException("Agriculteur introuvable.");
        }
        return user;
    }

    private Farmer loadProfile(User user) {
        return farmerRepository.findById(user.getId())
                .orElseGet(() -> fromRegistrationDetails(user));
    }

    private Farmer fromRegistrationDetails(User user) {
        Farmer farmer = new Farmer();
        farmer.setUserId(user.getId());
        registrationRequestRepository.findById(user.getEmail())
                .ifPresent(details -> copyDetails(details, farmer));
        return farmer;
    }

    private void copyDetails(RegistrationRequest details, Farmer farmer) {
        farmer.setFirstName(details.getFirstName());
        farmer.setLastName(details.getLastName());
        farmer.setPhone(details.getPhone());
        farmer.setAgriculturalStatus(details.getAgriculturalStatus());
        farmer.setFarmName(details.getFarmName());
        farmer.setGovernorate(details.getGovernorate());
        farmer.setDelegation(details.getDelegation());
        farmer.setFarmAddress(details.getFarmAddress());
        farmer.setTotalAreaHectares(details.getTotalAreaHectares());
        farmer.setOrchardCount(details.getOrchardCount());
        farmer.setOliveVarieties(details.getOliveVarieties());
        farmer.setOliveTreeCount(details.getOliveTreeCount());
    }

    private FarmerProfileResponse toResponse(User user, Farmer farmer) {
        return new FarmerProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                farmer.getFirstName(),
                farmer.getLastName(),
                farmer.getPhone(),
                farmer.getAgriculturalStatus(),
                farmer.getFarmName(),
                farmer.getGovernorate(),
                farmer.getDelegation(),
                farmer.getFarmAddress(),
                farmer.getTotalAreaHectares(),
                farmer.getOrchardCount(),
                farmer.getOliveVarieties(),
                farmer.getOliveTreeCount(),
                farmer.getUpdatedAt());
    }
}
