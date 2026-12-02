package elm.account.service;

import elm.account.dto.AuthLoginDTO;
import elm.common.LoginUser;

public interface AuthService {

    LoginUser login(AuthLoginDTO dto);
}
