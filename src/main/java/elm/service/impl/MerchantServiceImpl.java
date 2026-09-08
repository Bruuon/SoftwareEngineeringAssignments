package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.common.Result;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.MerchantRegisterDTO;
import elm.dto.MerchantResponseDTO;
import elm.entity.Merchant;
import elm.mapper.MerchantMapper;
import elm.service.MerchantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class MerchantServiceImpl implements MerchantService {

    @Autowired
    private MerchantMapper merchantMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public Result<Object> register(MerchantRegisterDTO dto) {
        // 参数校验
        if (dto.getUsername() == null || dto.getUsername().trim().isEmpty()) {
            throw new ParamException("用户名不能为空");
        }
        if (dto.getPassword() == null || dto.getPassword().length() < 6 || dto.getPassword().length() > 20) {
            throw new ParamException("密码长度必须在6-20位之间");
        }
        if (dto.getMerchantName() == null || dto.getMerchantName().trim().isEmpty()) {
            throw new ParamException("商家名称不能为空");
        }
        if (dto.getPhone() == null || dto.getPhone().trim().isEmpty()) {
            throw new ParamException("手机号不能为空");
        }

        // 检查用户名是否已存在
        Merchant existMerchant = merchantMapper.selectOne(
                new LambdaQueryWrapper<Merchant>()
                        .eq(Merchant::getUsername, dto.getUsername().trim())
        );
        if (existMerchant != null) {
            throw new DuplicateException("用户名已被注册");
        }

        // 检查手机号是否已存在
        existMerchant = merchantMapper.selectOne(
                new LambdaQueryWrapper<Merchant>()
                        .eq(Merchant::getPhone, dto.getPhone().trim())
        );
        if (existMerchant != null) {
            throw new DuplicateException("手机号已被注册");
        }

        // 创建商家（默认待审核）
        Merchant merchant = new Merchant();
        merchant.setUsername(dto.getUsername().trim());
        merchant.setPassword(passwordEncoder.encode(dto.getPassword()));
        merchant.setMerchantName(dto.getMerchantName().trim());
        merchant.setPhone(dto.getPhone().trim());
        merchant.setAddress(dto.getAddress() != null ? dto.getAddress().trim() : null);
        merchant.setStatus(0); // 待审核

        merchantMapper.insert(merchant);

        return Result.success(null, "注册成功，等待管理员审核");
    }

    @Override
    public MerchantResponseDTO getMerchantInfo(Long merchantId) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }

        MerchantResponseDTO dto = new MerchantResponseDTO();
        dto.setId(merchant.getId());
        dto.setUsername(merchant.getUsername());
        dto.setMerchantName(merchant.getMerchantName());
        dto.setPhone(merchant.getPhone());
        dto.setAddress(merchant.getAddress());
        dto.setStatus(merchant.getStatus());

        return dto;
    }
}