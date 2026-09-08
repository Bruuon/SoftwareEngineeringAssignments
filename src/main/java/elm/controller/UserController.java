package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.dto.UserResponseDTO;
import elm.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/v1")
public class UserController {

    @Autowired
    private UserService userService;

    /**
     * 用户注册
     * POST /api/v1/users → 201 Created
     */
    @PostMapping("/users")
    public ResponseEntity<Result<Object>> register(@Valid @RequestBody RegisterDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.register(dto));
    }

    /**
     * 查询当前用户个人信息
     * GET /api/v1/users/me → 200 OK
     */
    @GetMapping("/users/me")
    public ResponseEntity<Result<UserResponseDTO>> getCurrentUser() {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.error("未登录"));
        }
        return ResponseEntity.ok(userService.getCurrentUser(loginUser.getId()));
    }

    /**
     * 修改当前用户个人信息
     * PATCH /api/v1/users/me → 200 OK
     */
    @PatchMapping("/users/me")
    public ResponseEntity<Result<Object>> updateCurrentUser(@RequestBody UpdateUserDTO dto) {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.error("未登录"));
        }
        return ResponseEntity.ok(userService.updateCurrentUser(dto, loginUser.getId()));
    }
}