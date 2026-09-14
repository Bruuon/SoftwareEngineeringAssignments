package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.AuthLoginDTO;
import elm.entity.Admin;
import elm.entity.Merchant;
import elm.entity.User;
import elm.mapper.AdminMapper;
import elm.mapper.MerchantMapper;
import elm.mapper.UserMapper;
import elm.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImpl implements AuthService {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private MerchantMapper merchantMapper;

    @Autowired
    private AdminMapper adminMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public Result<Object> login(AuthLoginDTO dto) {
        String role = dto.getRole() == null ? null : dto.getRole().trim();
        String account = dto.getAccount() == null ? null : dto.getAccount().trim();
        String password = dto.getPassword();

        // 1. 角色校验
        if (role == null || role.isEmpty()) {
            throw new ParamException("登录角色不能为空");
        }

        UserRole userRole;
        try {
            userRole = UserRole.valueOf(role);
        } catch (IllegalArgumentException e) {
            throw new ParamException("不支持的登录角色");
        }

        // 2. 账号不能为空
        if (account == null || account.isEmpty()) {
            throw new ParamException("账号不能为空");
        }

        // 3. 密码不能为空
        if (password == null || password.isEmpty()) {
            throw new ParamException("密码不能为空");
        }

        // 4. 根据不同角色查询不同表
        switch (userRole) {
            case CUSTOMER:
                return loginCustomer(account, password);
            case MERCHANT:
                return loginMerchant(account, password);
            case ADMIN:
                return loginAdmin(account, password);
            default:
                throw new ParamException("不支持的登录角色");
        }
    }

    private Result<Object> loginCustomer(String account, String password) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getPhone, account));

        if (user == null) {
            throw new NotFoundException("用户不存在");
        }

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new ParamException("手机号或密码错误");
        }

        Integer status = user.getStatus();
        if (status == null || status == 0) {
            throw new ForbiddenException("账号已被禁用");
        }

        LoginUser loginUser = new LoginUser(user.getId(), UserRole.CUSTOMER);
        return Result.success(loginUser, "登录成功");
    }

            private Result<Object> loginMerchant(String account, String password) {
        Merchant merchant = merchantMapper.selectOne(new LambdaQueryWrapper<Merchant>()
                .eq(Merchant::getPhone, account));

        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }

        if (!passwordEncoder.matches(password, merchant.getPassword())) {
            throw new ParamException("手机号或密码错误");
        }

        Integer auditStatus = merchant.getAuditStatus();
        if (auditStatus == null || auditStatus == 0) {
            throw new ForbiddenException("商家账号待审核");
        }
        if (auditStatus == 2) {
            String reason = merchant.getRejectReason();
            String msg = (reason == null || reason.trim().isEmpty())
                    ? "商家注册申请已被拒绝"
                    : "商家注册申请已被拒绝，原因：" + reason;
            throw new ForbiddenException(msg);
        }

        Integer accountStatus = merchant.getAccountStatus();
        if (accountStatus == null || accountStatus == 0) {
            throw new ForbiddenException("商家账号已被禁用");
        }

        LoginUser loginUser = new LoginUser(merchant.getId(), UserRole.MERCHANT);
        return Result.success(loginUser, "登录成功");
    }

    private Result<Object> loginAdmin(String account, String password) {
        Admin admin = adminMapper.selectOne(new LambdaQueryWrapper<Admin>()
                .eq(Admin::getAccount, account));

        if (admin == null) {
            throw new NotFoundException("管理员不存在");
        }

        if (!passwordEncoder.matches(password, admin.getPassword())) {
            throw new ParamException("账号或密码错误");
        }

        Integer status = admin.getStatus();
        if (status == null || status == 0) {
            throw new ForbiddenException("管理员账号已被禁用");
        }

        LoginUser loginUser = new LoginUser(admin.getId(), UserRole.ADMIN);
        return Result.success(loginUser, "登录成功");
    }
}