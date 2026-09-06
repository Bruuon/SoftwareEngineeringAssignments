package elm.service;
import elm.common.Result;
import elm.dto.LoginDTO;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.entity.User;

public interface UserService 
{
    Result<Object> register(RegisterDTO dto);
    Result<Object> login(LoginDTO dto);
    Result<User> getCurrentUser(Long userId);
    Result<Object> updateCurrentUser(UpdateUserDTO dto, Long userId);
}
