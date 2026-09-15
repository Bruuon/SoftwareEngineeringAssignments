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

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class MerchantServiceImpl implements MerchantService {

    @Autowired
    private MerchantMapper merchantMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public Result<Object> register(MerchantRegisterDTO dto) {
        // 参数校验
        if (dto.getPhone() == null || dto.getPhone().trim().isEmpty()) {
            throw new ParamException("手机号不能为空");
        }
        if (!dto.getPhone().trim().matches("^1[3-9]\\d{9}$")) {
            throw new ParamException("手机号格式不正确，应为 11 位手机号");
        }
        if (dto.getPassword() == null || dto.getPassword().length() < 6 || dto.getPassword().length() > 20) {
            throw new ParamException("密码长度必须在6-20位之间");
        }
        if (dto.getMerchantName() == null || dto.getMerchantName().trim().isEmpty()) {
            throw new ParamException("商家名称不能为空");
        }
        if (dto.getContactName() == null || dto.getContactName().trim().isEmpty()) {
            throw new ParamException("联系人姓名不能为空");
        }

        // 检查手机号是否已存在
        Merchant existMerchant = merchantMapper.selectOne(
                new LambdaQueryWrapper<Merchant>()
                        .eq(Merchant::getPhone, dto.getPhone().trim())
        );

        if (existMerchant != null) {
            Integer auditStatus = existMerchant.getAuditStatus();

            // 已通过审核：不允许重复注册
            if (auditStatus != null && auditStatus == 1) {
                throw new DuplicateException("手机号已被注册");
            }

            // 待审核：不允许重复提交
            if (auditStatus != null && auditStatus == 0) {
                throw new DuplicateException("该手机号已提交申请，请等待审核");
            }

            // 被拒绝：允许重新提交，覆盖旧记录
            existMerchant.setPassword(passwordEncoder.encode(dto.getPassword()));
            existMerchant.setMerchantName(dto.getMerchantName().trim());
            existMerchant.setContactName(dto.getContactName().trim());
            existMerchant.setAuditStatus(0);      // 重新待审核
            existMerchant.setAccountStatus(0);    // 账号保持禁用
            existMerchant.setRejectReason(null);  // 清空旧的拒绝原因

            merchantMapper.updateById(existMerchant);

            return Result.success(null, "重新提交成功，等待管理员审核");
        }

        // 手机号从未注册过：新建
        Merchant merchant = new Merchant();
        merchant.setPhone(dto.getPhone().trim());
        merchant.setPassword(passwordEncoder.encode(dto.getPassword()));
        merchant.setMerchantName(dto.getMerchantName().trim());
        merchant.setContactName(dto.getContactName().trim());
        merchant.setAuditStatus(0);
        merchant.setAccountStatus(0);

        merchantMapper.insert(merchant);

        return Result.success(null, "注册成功，等待管理员审核");
    }

    @Override
    public MerchantResponseDTO getMerchantInfo(Long merchantId) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }
        return toResponseDTO(merchant);
    }

    @Override
    public void auditMerchant(Long merchantId, Integer status, String reason) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (status == null || (status != 1 && status != 2)) {
            throw new ParamException("审核状态必须为1(通过)或2(拒绝)");
        }

        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }

        if (merchant.getAuditStatus() != 0) {
            throw new ParamException("该商家已审核，不可重复操作");
        }

        merchant.setAuditStatus(status);
        merchant.setReviewedAt(LocalDateTime.now());

        if (status == 1) {
            merchant.setAccountStatus(1);
            merchant.setRejectReason(null);
        } else {
            merchant.setAccountStatus(0);
            merchant.setRejectReason(reason);
        }

        merchantMapper.updateById(merchant);
    }

    @Override
    public List<MerchantResponseDTO> listAll() {
        List<Merchant> merchants = merchantMapper.selectList(
                new LambdaQueryWrapper<Merchant>().orderByDesc(Merchant::getCreatedAt)
        );
        return merchants.stream()
                .map(this::toResponseDTO)
                .collect(Collectors.toList());
    }

    @Override
    public void disableMerchant(Long merchantId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }

        if (merchant.getAuditStatus() == null || merchant.getAuditStatus() != 1) {
            throw new ParamException("该商家未通过审核，不可停用");
        }

        if (merchant.getAccountStatus() != null && merchant.getAccountStatus() == 0) {
            throw new ParamException("该商家账号已处于停用状态");
        }

        merchant.setAccountStatus(0);
        merchantMapper.updateById(merchant);
    }

    @Override
    public void enableMerchant(Long merchantId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }

        if (merchant.getAuditStatus() == null || merchant.getAuditStatus() != 1) {
            throw new ParamException("该商家未通过审核，不可启用");
        }

        if (merchant.getAccountStatus() != null && merchant.getAccountStatus() == 1) {
            throw new ParamException("该商家账号已处于启用状态");
        }

        merchant.setAccountStatus(1);
        merchantMapper.updateById(merchant);
    }

    private MerchantResponseDTO toResponseDTO(Merchant merchant) {
        MerchantResponseDTO dto = new MerchantResponseDTO();
        dto.setId(merchant.getId());
        dto.setPhone(merchant.getPhone());
        dto.setMerchantName(merchant.getMerchantName());
        dto.setContactName(merchant.getContactName());
        dto.setAuditStatus(merchant.getAuditStatus());
        dto.setAccountStatus(merchant.getAccountStatus());
        dto.setRejectReason(merchant.getRejectReason());
        return dto;
    }
}