package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.*;
import java.util.List;
import java.util.UUID;

public interface UserService {
    UserResponse create(UserCreateRequest request);
    UserResponse invite(UserInvitationRequest request);
    List<UserResponse> findAll();
    UserResponse findById(UUID id);
    UserResponse update(UUID id, UserUpdateRequest request);
    void delete(UUID id);
}