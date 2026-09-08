package elm.service;

import elm.common.Result;
import elm.dto.AuthLoginDTO;

public interface AuthService 
{
    Result<Object> login(AuthLoginDTO dto);
}