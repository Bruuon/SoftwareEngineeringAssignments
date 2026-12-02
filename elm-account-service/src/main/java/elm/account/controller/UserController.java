package elm.account.controller;

import elm.account.dto.RegisterDTO;
import elm.account.dto.UpdateUserDTO;
import elm.account.dto.UserResponseDTO;
import elm.account.service.UserService;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserContext;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /** 用户注册 POST /api/v1/users → 201 Created */
    @PostMapping("/users")
    public ResponseEntity<Result<Object>> register(@Valid @RequestBody RegisterDTO dto) {
        userService.register(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(Result.success(null, "注册成功"));
    }

    /** 查询当前用户个人信息 GET /api/v1/users/me → 200 OK */
    @GetMapping("/users/me")
    public ResponseEntity<Result<UserResponseDTO>> getCurrentUser() {
        LoginUser loginUser = UserContext.getCurrentUser();
        if (loginUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Result.error("未登录"));
        }
        return ResponseEntity.ok(Result.success(userService.getCurrentUser(loginUser.getId())));
    }

    /** 修改当前用户个人信息 PATCH /api/v1/users/me → 200 OK */
    @PatchMapping("/users/me")
    public ResponseEntity<Result<Object>> updateCurrentUser(@RequestBody UpdateUserDTO dto) {
        LoginUser loginUser = UserContext.getCurrentUser();
        if (loginUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Result.error("未登录"));
        }
        userService.updateCurrentUser(dto, loginUser.getId());
        return ResponseEntity.ok(Result.success(null, "修改成功"));
    }
}
