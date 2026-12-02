package elm.account.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.account.domain.AccountStatus;
import elm.account.domain.RegistrationRules;
import elm.account.dto.RegisterDTO;
import elm.account.dto.UpdateUserDTO;
import elm.account.dto.UserResponseDTO;
import elm.account.entity.User;
import elm.account.mapper.RegistrationOutboxMapper;
import elm.account.mapper.UserMapper;
import elm.account.service.UserService;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import lombok.RequiredArgsConstructor;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;

    /** 注册记录和待发送消息同时提交，避免服务重启时丢失注册事件。 */
    private final RegistrationOutboxMapper outbox;

    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void register(RegisterDTO dto) {
        // 密码长度校验
        RegistrationRules.requirePassword(dto.getPassword());

        // 手机号不能为空
        RegistrationRules.requirePhone(dto.getPhone());

        // 昵称不能为空
        if (dto.getNickname() == null || dto.getNickname().trim().isEmpty()) {
            throw new ParamException("昵称不能为空");
        }

        // 检查手机号是否已被注册
        User existUser =
                userMapper.selectOne(
                        new LambdaQueryWrapper<User>().eq(User::getPhone, dto.getPhone()));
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
        user.setStatus(AccountStatus.ENABLED);

        userMapper.insert(user);

        // 消息发送成功后由发送任务删除待发记录。
        outbox.enqueue(user.getId());
    }

    @Override
    public UserResponseDTO getCurrentUser(Long userId) {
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

        return dto;
    }

    @Override
    public void updateCurrentUser(UpdateUserDTO dto, Long userId) {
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
    }
}
