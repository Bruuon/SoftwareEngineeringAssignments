package elm.account.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.account.domain.AccountStatus;
import elm.account.domain.MerchantAuditStatus;
import elm.account.domain.RegistrationOutcome;
import elm.account.domain.RegistrationRules;
import elm.account.dto.MerchantRegisterDTO;
import elm.account.dto.MerchantResponseDTO;
import elm.account.entity.Merchant;
import elm.account.mapper.MerchantMapper;
import elm.account.service.MerchantService;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import lombok.RequiredArgsConstructor;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MerchantServiceImpl implements MerchantService {

    private final MerchantMapper merchantMapper;

    private final PasswordEncoder passwordEncoder;

    private final Clock clock;

    @Override
    public RegistrationOutcome register(MerchantRegisterDTO dto) {
        // 参数校验
        String phone = RegistrationRules.requirePhone(dto.getPhone());
        RegistrationRules.requirePassword(dto.getPassword());
        if (dto.getMerchantName() == null || dto.getMerchantName().trim().isEmpty()) {
            throw new ParamException("商家名称不能为空");
        }
        if (dto.getContactName() == null || dto.getContactName().trim().isEmpty()) {
            throw new ParamException("联系人姓名不能为空");
        }

        // 检查手机号是否已存在
        Merchant existMerchant =
                merchantMapper.selectOne(
                        new LambdaQueryWrapper<Merchant>().eq(Merchant::getPhone, phone));

        boolean resubmitted = existMerchant != null;
        Merchant merchant = resubmitted ? existMerchant : new Merchant();
        if (resubmitted) {
            requireResubmittable(merchant);
        }
        merchant.setPhone(phone);
        merchant.setPassword(passwordEncoder.encode(dto.getPassword()));
        merchant.setMerchantName(dto.getMerchantName().trim());
        merchant.setContactName(dto.getContactName().trim());
        merchant.setAuditStatus(MerchantAuditStatus.PENDING);
        merchant.setAccountStatus(AccountStatus.DISABLED);
        merchant.setRejectReason(null);

        if (resubmitted) {
            merchantMapper.updateById(merchant);
            return RegistrationOutcome.RESUBMITTED;
        }
        merchantMapper.insert(merchant);
        return RegistrationOutcome.SUBMITTED;
    }

    private void requireResubmittable(Merchant merchant) {
        if (Objects.equals(merchant.getAuditStatus(), MerchantAuditStatus.APPROVED)) {
            throw new DuplicateException("手机号已被注册");
        }
        if (Objects.equals(merchant.getAuditStatus(), MerchantAuditStatus.PENDING)) {
            throw new DuplicateException("该手机号已提交申请，请等待审核");
        }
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
        if (!Objects.equals(status, MerchantAuditStatus.APPROVED)
                && !Objects.equals(status, MerchantAuditStatus.REJECTED)) {
            throw new ParamException("审核状态必须为1(通过)或2(拒绝)");
        }

        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }

        if (!Objects.equals(merchant.getAuditStatus(), MerchantAuditStatus.PENDING)) {
            throw new ParamException("该商家已审核，不可重复操作");
        }

        merchant.setAuditStatus(status);
        merchant.setReviewedAt(LocalDateTime.now(clock));

        if (Objects.equals(status, MerchantAuditStatus.APPROVED)) {
            merchant.setAccountStatus(AccountStatus.ENABLED);
            merchant.setRejectReason(null);
        } else {
            merchant.setAccountStatus(AccountStatus.DISABLED);
            merchant.setRejectReason(reason);
        }

        merchantMapper.updateById(merchant);
    }

    @Override
    public List<MerchantResponseDTO> listAll() {
        List<Merchant> merchants =
                merchantMapper.selectList(
                        new LambdaQueryWrapper<Merchant>().orderByDesc(Merchant::getCreatedAt));
        return merchants.stream().map(this::toResponseDTO).collect(Collectors.toList());
    }

    @Override
    public void disableMerchant(Long merchantId) {
        changeAccountStatus(merchantId, AccountStatus.DISABLED, "停用");
    }

    @Override
    public void enableMerchant(Long merchantId) {
        changeAccountStatus(merchantId, AccountStatus.ENABLED, "启用");
    }

    private void changeAccountStatus(Long merchantId, int target, String operation) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        Merchant merchant = merchantMapper.selectById(merchantId);
        if (merchant == null) {
            throw new NotFoundException("商家不存在");
        }
        if (!Objects.equals(merchant.getAuditStatus(), MerchantAuditStatus.APPROVED)) {
            throw new ParamException("该商家未通过审核，不可" + operation);
        }
        if (Objects.equals(merchant.getAccountStatus(), target)) {
            throw new ParamException("该商家账号已处于" + operation + "状态");
        }
        merchant.setAccountStatus(target);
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
