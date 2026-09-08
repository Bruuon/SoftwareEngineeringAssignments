package elm.controller;

import elm.common.LoginUser;
import elm.common.Result;
import elm.dto.AuthLoginDTO;
import elm.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    /**
     * 统一登录
     * POST /api/v1/auth/login
     * 请求体：{ "role": "CUSTOMER", "account": "13800000000", "password": "123456" }
     */
    @PostMapping("/login")
    public ResponseEntity<Result<Object>> login(@RequestBody AuthLoginDTO dto, HttpSession session) {
        Result<Object> result = authService.login(dto);

        if (result.getCode() == 1 && result.getData() != null) {
            LoginUser loginUser = (LoginUser) result.getData();
            session.setAttribute("loginUser", loginUser);
        }

        return ResponseEntity.ok(result);
    }
}