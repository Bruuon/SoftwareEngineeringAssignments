package elm.account.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.account.domain.AccountStatus;
import elm.account.domain.MerchantAuditStatus;
import elm.account.domain.RegistrationRules;
import elm.account.dto.AuthLoginDTO;
import elm.account.dto.ChangePasswordDTO;
import elm.account.entity.Admin;
import elm.account.entity.Merchant;
import elm.account.entity.User;
import elm.account.mapper.AdminMapper;
import elm.account.mapper.MerchantMapper;
import elm.account.mapper.UserMapper;
import elm.account.service.AuthService;
import elm.common.LoginUser;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import lombok.RequiredArgsConstructor;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;

    private final MerchantMapper merchantMapper;

    private final AdminMapper adminMapper;

    private final PasswordEncoder passwordEncoder;

    @Override
    public LoginUser login(AuthLoginDTO dto) {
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

    private LoginUser loginCustomer(String account, String password) {
        User user =
                userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getPhone, account));

        if (user == null) {
            throw new NotFoundException("用户不存在");
        }

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new ParamException("手机号或密码错误");
        }

        Integer status = user.getStatus();
        if (!Objects.equals(status, AccountStatus.ENABLED)) {
            throw new ForbiddenException("账号已被禁用");
        }

        return new LoginUser(user.getId(), UserRole.CUSTOMER);
    }

    private LoginUser loginMerchant(String account, String password) {
        Merchant merchant =
                merchantMapper.selectOne(
                        new LambdaQueryWrapper<Merchant>().eq(Merchant::getPhone, account));

        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }

        if (!passwordEncoder.matches(password, merchant.getPassword())) {
            throw new ParamException("手机号或密码错误");
        }

        Integer auditStatus = merchant.getAuditStatus();
        if (auditStatus == null || Objects.equals(auditStatus, MerchantAuditStatus.PENDING)) {
            throw new ForbiddenException("商家账号待审核");
        }
        if (Objects.equals(auditStatus, MerchantAuditStatus.REJECTED)) {
            String reason = merchant.getRejectReason();
            String msg =
                    (reason == null || reason.trim().isEmpty())
                            ? "商家注册申请已被拒绝"
                            : "商家注册申请已被拒绝，原因：" + reason;
            throw new ForbiddenException(msg);
        }

        Integer accountStatus = merchant.getAccountStatus();
        if (!Objects.equals(accountStatus, AccountStatus.ENABLED)) {
            throw new ForbiddenException("商家账号已被禁用");
        }

        return new LoginUser(merchant.getId(), UserRole.MERCHANT);
    }

    private LoginUser loginAdmin(String account, String password) {
        Admin admin =
                adminMapper.selectOne(
                        new LambdaQueryWrapper<Admin>().eq(Admin::getAccount, account));

        if (admin == null) {
            throw new NotFoundException("管理员不存在");
        }

        if (!passwordEncoder.matches(password, admin.getPassword())) {
            throw new ParamException("账号或密码错误");
        }

        Integer status = admin.getStatus();
        if (!Objects.equals(status, AccountStatus.ENABLED)) {
            throw new ForbiddenException("管理员账号已被禁用");
        }

        return new LoginUser(admin.getId(), UserRole.ADMIN);
    }

    @Override
    public void changePassword(LoginUser loginUser, ChangePasswordDTO dto) {
        if (loginUser == null || loginUser.getId() == null || loginUser.getRole() == null) {
            throw new ParamException("用户信息无效");
        }
        if (dto == null || dto.getOldPassword() == null || dto.getOldPassword().isEmpty()) {
            throw new ParamException("原密码不能为空");
        }
        RegistrationRules.requirePassword(dto.getNewPassword());
        if (Objects.equals(dto.getOldPassword(), dto.getNewPassword())) {
            throw new ParamException("新密码不能与原密码相同");
        }

        switch (loginUser.getRole()) {
            case CUSTOMER:
                changeCustomerPassword(loginUser.getId(), dto.getOldPassword(), dto.getNewPassword());
                break;
            case MERCHANT:
                changeMerchantPassword(loginUser.getId(), dto.getOldPassword(), dto.getNewPassword());
                break;
            case ADMIN:
                changeAdminPassword(loginUser.getId(), dto.getOldPassword(), dto.getNewPassword());
                break;
            default:
                throw new ParamException("不支持的账号角色");
        }
    }

    private void changeCustomerPassword(Long userId, String oldPassword, String newPassword) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new NotFoundException("用户不存在");
        }
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new ParamException("原密码错误");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
    }

    private void changeMerchantPassword(Long merchantId, String oldPassword, String newPassword) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }
        if (!passwordEncoder.matches(oldPassword, merchant.getPassword())) {
            throw new ParamException("原密码错误");
        }
        merchant.setPassword(passwordEncoder.encode(newPassword));
        merchantMapper.updateById(merchant);
    }

    private void changeAdminPassword(Long adminId, String oldPassword, String newPassword) {
        Admin admin = adminMapper.selectById(adminId);
        if (admin == null) {
            throw new NotFoundException("管理员不存在");
        }
        if (!passwordEncoder.matches(oldPassword, admin.getPassword())) {
            throw new ParamException("原密码错误");
        }
        admin.setPassword(passwordEncoder.encode(newPassword));
        adminMapper.updateById(admin);
    }
}
