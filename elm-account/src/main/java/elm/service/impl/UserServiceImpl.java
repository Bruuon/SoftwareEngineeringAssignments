package elm.service.impl;

import elm.common.Result;
import elm.common.event.UserRegisteredEvent;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.dto.UserResponseDTO;
import elm.entity.User;
import elm.mapper.UserMapper;
import elm.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserServiceImpl implements UserService {

    @Autowired
    private UserMapper userMapper;

    /** 注册成功后广播事件，红包等下游模块自行订阅，本模块不依赖它们 */
    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public Result<Object> register(RegisterDTO dto) {
        // 密码长度校验
        if (dto.getPassword() == null || dto.getPassword().length() < 6 || dto.getPassword().length() > 20) {
            throw new ParamException("密码长度必须在6-20位之间");
        }

        // 手机号不能为空
        if (dto.getPhone() == null || dto.getPhone().trim().isEmpty()) {
            throw new ParamException("手机号不能为空");
        }
        if (!dto.getPhone().trim().matches("^1[3-9]\\d{9}$")) {
    throw new ParamException("手机号格式不正确，应为 11 位手机号");
}

        // 昵称不能为空
        if (dto.getNickname() == null || dto.getNickname().trim().isEmpty()) {
            throw new ParamException("昵称不能为空");
        }

        // 检查手机号是否已被注册
        User existUser = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getPhone, dto.getPhone())
        );
        if (existUser != null) {
            throw new DuplicateException("手机号已被注册");
        }

        // 密码加密
        String encryptedPassword = passwordEncoder.encode(dto.getPassword());

        // 创建新用户
        User user = new User();
        user.setPhone(dto.getPhone());
        user.setPassword(encryptedPassword);
        user.setNickname(dto.getNickname().trim());
        user.setStatus(1);

        userMapper.insert(user);

        // 注册成功后广播，红包模块据此发新人红包；本模块不知道也不关心谁在听
        eventPublisher.publishEvent(new UserRegisteredEvent(user.getId()));

        return Result.success(null, "注册成功");
    }

    @Override
    public Result<UserResponseDTO> getCurrentUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new NotFoundException("用户不存在");
        }

        UserResponseDTO dto = new UserResponseDTO();
        dto.setId(user.getId());
        dto.setPhone(user.getPhone());
        dto.setNickname(user.getNickname());
        dto.setGender(user.getGender());
        dto.setAvatar(user.getAvatar());
        dto.setStatus(user.getStatus());

        return Result.success(dto);
    }

    @Override
    public Result<Object> updateCurrentUser(UpdateUserDTO dto, Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new NotFoundException("用户不存在");
        }

        if (dto.getNickname() != null && !dto.getNickname().trim().isEmpty()) {
            user.setNickname(dto.getNickname().trim());
        }
        if (dto.getGender() != null) {
            user.setGender(dto.getGender());
        }
        if (dto.getAvatar() != null && !dto.getAvatar().trim().isEmpty()) {
            user.setAvatar(dto.getAvatar().trim());
        }

        userMapper.updateById(user);
        return Result.success(null, "修改成功");
    }
}