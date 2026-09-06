package elm.service.impl;

import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.LoginDTO;
import elm.dto.RegisterDTO;
import elm.dto.UpdateUserDTO;
import elm.entity.User;
import elm.mapper.UserMapper;
import elm.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

@Service
public class UserServiceImpl implements UserService 
{

    @Autowired
    private UserMapper userMapper;

    @Override
    public Result<Object> register(RegisterDTO dto) 
    {
        // 1. 密码长度校验（6-20位）
        if (dto.getPassword() == null || dto.getPassword().length() < 6 || dto.getPassword().length() > 20) 
            {
            throw new ParamException("密码长度必须在6-20位之间");
        }

        // 2. 检查手机号是否已被注册
        User existUser = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getPhone, dto.getPhone())
        );
        if (existUser != null) 
        {
            throw new DuplicateException("手机号已被注册");
        }

        // 3. 密码加密
        String encryptedPassword = DigestUtils.md5DigestAsHex(
                dto.getPassword().getBytes(StandardCharsets.UTF_8)
        );

        // 4. 创建新用户
        User user = new User();
        user.setPhone(dto.getPhone());
        user.setPassword(encryptedPassword);
        user.setNickname(dto.getNickname());
        user.setStatus(1);

        userMapper.insert(user);

        return Result.success(null, "注册成功");
    }

    @Override
    public Result<Object> login(LoginDTO dto) 
    {
        // 1. 根据手机号查询用户
        User user = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getPhone, dto.getPhone())
        );

        // 2. 用户不存在
        if (user == null) 
        {
            throw new NotFoundException("用户不存在");
        }

        // 3. 密码加密后比对
        String encryptedPassword = DigestUtils.md5DigestAsHex(
                dto.getPassword().getBytes(StandardCharsets.UTF_8)
        );
        if (!encryptedPassword.equals(user.getPassword())) 
        {
            throw new ParamException("手机号或密码错误");
        }

        // 4. 检查账号状态
        if (user.getStatus() == 0) 
        {
            throw new ForbiddenException("账号已被禁用");
        }

        // 5. 登录成功，返回 LoginUser
        LoginUser loginUser = new LoginUser(user.getId(), UserRole.USER);
        return Result.success(loginUser, "登录成功");
    }

    @Override
    public Result<User> getCurrentUser(Long userId) 
    {
        User user = userMapper.selectById(userId);
        if (user == null) 
        {
            throw new NotFoundException("用户不存在");
        }
        user.setPassword(null);
        return Result.success(user);
    }

    @Override
    public Result<Object> updateCurrentUser(UpdateUserDTO dto, Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) 
        {
            throw new NotFoundException("用户不存在");
        }

        if (dto.getNickname() != null) 
        {
            user.setNickname(dto.getNickname());
        }

        if (dto.getGender() != null)
        {
            user.setGender(dto.getGender());
        }
        
        if (dto.getAvatar() != null)
        {
            user.setAvatar(dto.getAvatar());
        }

        userMapper.updateById(user);
        return Result.success(null, "修改成功");
    }
}