package elm.service;

import elm.common.Result;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.dto.UserResponseDTO;

public interface UserService 
{

    Result<Object> register(RegisterDTO dto);
    Result<UserResponseDTO> getCurrentUser(Long userId);
    Result<Object> updateCurrentUser(UpdateUserDTO dto, Long userId);
}