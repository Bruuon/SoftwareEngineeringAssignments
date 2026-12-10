package elm.account.service;

import elm.account.dto.AuthLoginDTO;
import elm.account.dto.ChangePasswordDTO;
import elm.common.LoginUser;

public interface AuthService {

    LoginUser login(AuthLoginDTO dto);

    void changePassword(LoginUser loginUser, ChangePasswordDTO dto);
}
