package oliveconnectBE.service.impl;

import oliveconnectBE.dao.FarmerRepository;
import oliveconnectBE.dao.RegistrationRequestDetailsRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.dto.FarmerProfileRequest;
import oliveconnectBE.dto.FarmerProfileResponse;
import oliveconnectBE.entities.Farmer;
import oliveconnectBE.entities.RegistrationRequestDetails;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.exception.ResourceNotFoundException;
import oliveconnectBE.service.interfaces.FarmerService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class FarmerServiceImpl implements FarmerService {

    private final FarmerRepository farmerRepository;
    private final RegistrationRequestDetailsRepository registrationDetailsRepository;
    private final UserRepository userRepository;

    public FarmerServiceImpl(FarmerRepository farmerRepository,
                             RegistrationRequestDetailsRepository registrationDetailsRepository,
                             UserRepository userRepository) {
        this.farmerRepository = farmerRepository;
        this.registrationDetailsRepository = registrationDetailsRepository;
        this.userRepository = userRepository;
    }

    @Override
    public FarmerProfileResponse findMine(UUID userId) {
        return findById(userId);
    }

    @Override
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

        user.setFullName(farmer.getFirstName() + " " + farmer.getLastName());
        userRepository.save(user);
        return toResponse(user, farmer);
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
        registrationDetailsRepository.findById(user.getEmail())
                .ifPresent(details -> copyDetails(details, farmer));
        return farmer;
    }

    private void copyDetails(RegistrationRequestDetails details, Farmer farmer) {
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
