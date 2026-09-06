package elm.controller;

import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.dto.LoginDTO;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.entity.User;
import elm.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    @Autowired
    private UserService userService;

    /**
     * 用户注册
     * POST /api/v1/users → 201 Created
     */
    @PostMapping
    public ResponseEntity<Result<Object>> register(@RequestBody RegisterDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.register(dto));
    }

    /**
     * 用户登录
     * POST /api/v1/users/login → 200 OK
     */
    @PostMapping("/login")
    public ResponseEntity<Result<Object>> login(@RequestBody LoginDTO dto, HttpSession session) {
        Result<Object> result = userService.login(dto);

        if (result.getCode() == 1 && result.getData() != null) {
            LoginUser loginUser = (LoginUser) result.getData();
            session.setAttribute("loginUser", loginUser);
        }

        return ResponseEntity.ok(result);
    }

    /**
     * 查询当前用户个人信息
     * GET /api/v1/users/me → 200 OK
     */
    @GetMapping("/me")
    public ResponseEntity<Result<User>> getCurrentUser(HttpSession session) {
        LoginUser loginUser = (LoginUser) session.getAttribute("loginUser");
        if (loginUser == null) {
            // 401 不经过全局异常处理器，直接在 Controller 层返回
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.error("未登录"));
        }
        return ResponseEntity.ok(userService.getCurrentUser(loginUser.getId()));
    }

    /**
     * 修改当前用户个人信息
     * PATCH /api/v1/users/me → 200 OK
     */
    @PatchMapping("/me")
    public ResponseEntity<Result<Object>> updateCurrentUser(
            @RequestBody UpdateUserDTO dto,
            HttpSession session) {
        LoginUser loginUser = (LoginUser) session.getAttribute("loginUser");
        if (loginUser == null) {
            // 401 不经过全局异常处理器，直接在 Controller 层返回
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.error("未登录"));
        }
        return ResponseEntity.ok(userService.updateCurrentUser(dto, loginUser.getId()));
    }
}