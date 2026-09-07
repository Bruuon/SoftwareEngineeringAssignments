package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.AuthLoginDTO;
import elm.entity.User;
import elm.mapper.UserMapper;
import elm.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImpl implements AuthService {

    private static final String ROLE_CUSTOMER = "CUSTOMER";
    private static final String ROLE_MERCHANT = "MERCHANT";

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public Result<Object> login(AuthLoginDTO dto) {
        // 1. role 和 account 做 trim，密码保持原样
        String role = dto.getRole() == null ? null : dto.getRole().trim();
        String account = dto.getAccount() == null ? null : dto.getAccount().trim();
        String password = dto.getPassword();

        // 2. 角色校验
        if (role == null || role.isEmpty()) {
            throw new ParamException("登录角色不能为空");
        }
        if (!ROLE_CUSTOMER.equals(role) && !ROLE_MERCHANT.equals(role)) {
            throw new ParamException("不支持的登录角色");
        }
        if (ROLE_MERCHANT.equals(role)) {
            throw new ParamException("商家登录暂未实现");
        }

        // 3. 账号不能为空
        if (account == null || account.isEmpty()) {
            throw new ParamException("账号不能为空");
        }

        // 4. 密码不能为空
        if (password == null || password.isEmpty()) {
            throw new ParamException("密码不能为空");
        }

        // 5. 查询用户
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getPhone, account));

        // 6. 用户不存在
        if (user == null) {
            throw new NotFoundException("用户不存在");
        }

        // 7. 密码比对（BCrypt）
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new ParamException("手机号或密码错误");
        }

        // 8. 账号状态校验
        Integer status = user.getStatus();
        if (status == null || status == 0) {
            throw new ForbiddenException("账号已被禁用");
        }

        // 9. 登录成功
        LoginUser loginUser = new LoginUser(user.getId(), UserRole.USER);
        return Result.success(loginUser, "登录成功");
    }
}