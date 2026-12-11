package elm.account.controller;

import elm.account.dto.AuthLoginDTO;
import elm.account.dto.ChangePasswordDTO;
import elm.account.service.AuthService;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserContext;
import elm.common.auth.JwtTokens;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtTokens tokens;
    private final Duration lifetime;
    private final boolean secureCookie;

    public AuthController(
            AuthService authService,
            JwtTokens tokens,
            @Value("${elm.auth.ttl:PT30M}") Duration lifetime,
            @Value("${elm.auth.cookie-secure:false}") boolean secureCookie) {
        this.authService = authService;
        this.tokens = tokens;
        this.lifetime = lifetime;
        this.secureCookie = secureCookie;
    }

    @PostMapping("/login")
    public ResponseEntity<Result<LoginUser>> login(@RequestBody AuthLoginDTO credentials) {
        LoginUser user = authService.login(credentials);
        ResponseCookie cookie =
                ResponseCookie.from(JwtTokens.COOKIE_NAME, tokens.issue(user))
                        .httpOnly(true)
                        .secure(secureCookie)
                        .sameSite("Lax")
                        .path("/")
                        .maxAge(lifetime)
                        .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(Result.success(user, "登录成功"));
    }

    @PutMapping("/password")
    public ResponseEntity<Result<Object>> changePassword(@RequestBody ChangePasswordDTO dto) {
        LoginUser loginUser = UserContext.getCurrentUser();
        if (loginUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Result.error("未登录"));
        }
        authService.changePassword(loginUser, dto);
        ResponseCookie expiredCookie =
                ResponseCookie.from(JwtTokens.COOKIE_NAME, "")
                        .httpOnly(true)
                        .secure(secureCookie)
                        .sameSite("Lax")
                        .path("/")
                        .maxAge(0)
                        .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, expiredCookie.toString())
                .body(Result.success(null, "密码修改成功"));
    }
}
