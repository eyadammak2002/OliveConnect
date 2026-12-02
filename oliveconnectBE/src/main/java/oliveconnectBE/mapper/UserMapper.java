package oliveconnectBE.mapper;

import oliveconnectBE.dto.UserResponse;
import oliveconnectBE.entities.User;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {
    public UserResponse toResponse(User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getCreatedAt(), u.isEnabled(),
                u.getPreferredLanguage());
    }
}