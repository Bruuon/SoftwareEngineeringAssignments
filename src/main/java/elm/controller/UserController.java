package elm.controller;

import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.dto.AuthLoginDTO;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.entity.User;
import elm.service.AuthService;
import elm.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/v1")
public class UserController {

    @Autowired
    private UserService userService;

    @Autowired
    private AuthService authService;

    /**
     * 用户注册
     * POST /api/v1/users → 201 Created
     */
    @PostMapping("/users")
    public ResponseEntity<Result<Object>> register(@RequestBody RegisterDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.register(dto));
    }

    /**
     * 用户登录
     * POST /api/v1/users/login → 200 OK
     * 登录接口不拦截，由 Filter 白名单放行
     */
    @PostMapping("/users/login")
    public ResponseEntity<Result<Object>> login(@RequestBody AuthLoginDTO dto, HttpSession session) {
        Result<Object> result = authService.login(dto);

        if (result.getCode() == 1 && result.getData() != null) {
            LoginUser loginUser = (LoginUser) result.getData();
            session.setAttribute("loginUser", loginUser);
        }

        return ResponseEntity.ok(result);
    }

    /**
     * 查询当前用户个人信息
     * GET /api/v1/users/me → 200 OK
     * 已由 LoginCheckFilter 保证登录状态，直接从 request 获取
     */
    @GetMapping("/users/me")
    public ResponseEntity<Result<User>> getCurrentUser(HttpServletRequest request) {
        LoginUser loginUser = (LoginUser) request.getAttribute("loginUser");
        if (loginUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.error("未登录"));
        }
        return ResponseEntity.ok(userService.getCurrentUser(loginUser.getId()));
    }

    /**
     * 修改当前用户个人信息
     * PATCH /api/v1/users/me → 200 OK
     * 已由 LoginCheckFilter 保证登录状态，直接从 request 获取
     */
    @PatchMapping("/users/me")
    public ResponseEntity<Result<Object>> updateCurrentUser(
            @RequestBody UpdateUserDTO dto,
            HttpServletRequest request) {
        LoginUser loginUser = (LoginUser) request.getAttribute("loginUser");
        if (loginUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.error("未登录"));
        }
        return ResponseEntity.ok(userService.updateCurrentUser(dto, loginUser.getId()));
    }
}