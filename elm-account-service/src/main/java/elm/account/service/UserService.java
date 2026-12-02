package elm.account.service;

import elm.account.dto.RegisterDTO;
import elm.account.dto.UpdateUserDTO;
import elm.account.dto.UserResponseDTO;

public interface UserService {

    void register(RegisterDTO dto);

    UserResponseDTO getCurrentUser(Long userId);

    void updateCurrentUser(UpdateUserDTO dto, Long userId);
}
