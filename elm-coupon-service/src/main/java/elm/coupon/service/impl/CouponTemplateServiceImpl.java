package elm.coupon.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.common.UserContext;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.coupon.constant.CouponType;
import elm.coupon.constant.InflateMode;
import elm.coupon.constant.TemplateStatus;
import elm.coupon.constant.ValidMode;
import elm.coupon.dto.CreateTemplateDTO;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.CouponTemplateService;
import elm.coupon.support.Money;
import elm.coupon.support.TaskRules;
import elm.coupon.vo.ClaimableCouponTemplateVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 模板管理实现。
 *
 * <p>入参校验是本类的重心：运营在后台自助配置，一条错误配置上线就是资损， 所以每种类型必需的字段、金额精度、有效期模式、膨胀区间全部在这里拦。
 */
@Service
@RequiredArgsConstructor
public class CouponTemplateServiceImpl implements CouponTemplateService {

    private final CouponTemplateMapper templateMapper;

    private final CouponMapper couponMapper;
    private final ClaimableCouponCache claimableCache;

    @Override
    public List<CouponTemplate> list(Integer status, Long shopId) {
        LambdaQueryWrapper<CouponTemplate> wrapper =
                new LambdaQueryWrapper<CouponTemplate>()
                        .eq(status != null, CouponTemplate::getStatus, status)
                        .eq(shopId != null, CouponTemplate::getShopId, shopId)
                        .orderByDesc(CouponTemplate::getId);
        return templateMapper.selectList(wrapper);
    }

    @Override
    public List<ClaimableCouponTemplateVO> listClaimable(Long shopId) {
        LambdaQueryWrapper<CouponTemplate> wrapper =
                new LambdaQueryWrapper<CouponTemplate>()
                        .eq(CouponTemplate::getStatus, TemplateStatus.ACTIVE)
                        // 店铺页只展示"平台通用 + 本店专属"，别家的专属券不露出
                        .and(
                                shopId != null,
                                w ->
                                        w.isNull(CouponTemplate::getShopId)
                                                .or()
                                                .eq(CouponTemplate::getShopId, shopId))
                        .orderByDesc(CouponTemplate::getId);
        List<CouponTemplate> templates = claimableCache.read(shopId, () -> templateMapper.selectList(wrapper));
        if (templates == null) {
            return java.util.Collections.emptyList();
        }
        Long userId = UserContext.getCurrentId();
        return templates.stream()
                .map(
                        template ->
                                ClaimableCouponTemplateVO.from(
                                        template, claimedCount(userId, template.getId())))
                .collect(Collectors.toList());
    }

    private int claimedCount(Long userId, Long templateId) {
        if (userId == null || templateId == null) {
            return 0;
        }
        return couponMapper.selectCount(
                new LambdaQueryWrapper<Coupon>()
                        .eq(Coupon::getUserId, userId)
                        .eq(Coupon::getTemplateId, templateId));
    }

    @Override
    public CouponTemplate create(CreateTemplateDTO dto) {
        validate(dto);

        CouponTemplate t = new CouponTemplate();
        t.setName(dto.getName().trim());
        t.setType(dto.getType());
        // 折扣券没有"面额"概念，统一置 0，避免 null 落库
        t.setFaceValue(
                dto.getType() == CouponType.DISCOUNT ? 0L : Money.toCents(dto.getFaceValue()));
        t.setThreshold(Money.toCents(dto.getThreshold()));
        t.setDiscountRate(dto.getDiscountRate());
        t.setMaxDiscount(dto.getMaxDiscount() == null ? null : Money.toCents(dto.getMaxDiscount()));
        t.setCategoryId(dto.getCategoryId());
        t.setShopId(dto.getShopId());
        t.setValidMode(dto.getValidMode());
        t.setValidFrom(dto.getValidFrom());
        t.setValidTo(dto.getValidTo());
        t.setValidHours(dto.getValidHours());
        t.setTotalStock(dto.getTotalStock());
        t.setRemainingStock(dto.getTotalStock());
        t.setPerUserLimit(dto.getPerUserLimit());
        t.setStatus(TemplateStatus.DRAFT);

        boolean inflatable = Boolean.TRUE.equals(dto.getInflatable());
        t.setInflatable(inflatable);
        if (inflatable) {
            int mode = dto.getInflateMode() == null ? InflateMode.RANDOM : dto.getInflateMode();
            t.setInflateMode(mode);
            t.setInflateMax(Money.toCents(dto.getInflateMax()));
            t.setInflateTimes(dto.getInflateTimes());
            t.setInflateValidHours(dto.getInflateValidHours());
            if (mode == InflateMode.TASK) {
                // 任务增幅：元 → 分 → JSON
                Map<String, Long> rules = new LinkedHashMap<>();
                dto.getInflateTaskRules()
                        .forEach((task, yuan) -> rules.put(task, Money.toCents(yuan)));
                t.setInflateTaskRules(TaskRules.toJson(rules));
            } else {
                t.setInflateMinStep(Money.toCents(dto.getInflateMinStep()));
                t.setInflateMaxStep(Money.toCents(dto.getInflateMaxStep()));
            }
        }

        templateMapper.insert(t);
        return t;
    }

    @Override
    public CouponTemplate getById(Long id) {
        CouponTemplate t = templateMapper.selectById(id);
        if (t == null) {
            throw new NotFoundException("红包模板不存在");
        }
        return t;
    }

    @Override
    public void activate(Long id) {
        CouponTemplate t = getById(id);
        if (t.getStatus() != TemplateStatus.DRAFT && t.getStatus() != TemplateStatus.PAUSED) {
            throw new BusinessException("只有草稿或已暂停的模板可以上线");
        }
        t.setStatus(TemplateStatus.ACTIVE);
        templateMapper.updateById(t);
        claimableCache.invalidateAfterCommit();
    }

    @Override
    public void pause(Long id) {
        CouponTemplate t = getById(id);
        if (t.getStatus() != TemplateStatus.ACTIVE) {
            throw new BusinessException("只有生效中的模板可以暂停");
        }
        t.setStatus(TemplateStatus.PAUSED);
        templateMapper.updateById(t);
        claimableCache.invalidateAfterCommit();
    }

    @Override
    public void end(Long id) {
        CouponTemplate t = getById(id);
        if (t.getStatus() == TemplateStatus.ENDED) {
            throw new BusinessException("模板已结束");
        }
        t.setStatus(TemplateStatus.ENDED);
        templateMapper.updateById(t);
        claimableCache.invalidateAfterCommit();
    }

    // ---------------- 校验 ----------------

    private void validate(CreateTemplateDTO dto) {
        if (dto.getName() == null || dto.getName().trim().isEmpty()) {
            throw new ParamException("模板名称不能为空");
        }
        if (!CouponType.isValid(dto.getType())) {
            throw new ParamException("未知的红包类型：" + dto.getType());
        }
        validateAmounts(dto);
        validateValidity(dto);
        if (dto.getTotalStock() == null || dto.getTotalStock() <= 0) {
            throw new ParamException("发放总量必须大于 0");
        }
        if (dto.getPerUserLimit() == null || dto.getPerUserLimit() <= 0) {
            throw new ParamException("每人限领必须大于 0");
        }
        if (Boolean.TRUE.equals(dto.getInflatable())) {
            validateInflation(dto);
        }
    }

    private void validateAmounts(CreateTemplateDTO dto) {
        long threshold = Money.toCents(dto.getThreshold());
        if (threshold < 0) {
            throw new ParamException("门槛不能为负");
        }
        if (dto.getType() == CouponType.DISCOUNT) {
            if (dto.getDiscountRate() == null
                    || dto.getDiscountRate() < 1
                    || dto.getDiscountRate() > 99) {
                throw new ParamException("折扣率必须在 1~99 之间（百分制）");
            }
            if (dto.getMaxDiscount() == null || Money.toCents(dto.getMaxDiscount()) <= 0) {
                throw new ParamException("折扣券必须设置封顶金额");
            }
            return;
        }
        // 免配送费券面额 0 表示全免；其余类型面额必须为正
        long face = Money.toCents(dto.getFaceValue());
        if (dto.getType() == CouponType.FREE_DELIVERY ? face < 0 : face <= 0) {
            throw new ParamException(
                    dto.getType() == CouponType.FREE_DELIVERY ? "面额不能为负" : "面额必须大于 0");
        }
        if (dto.getType() == CouponType.CATEGORY && dto.getCategoryId() == null) {
            throw new ParamException("品类券必须指定适用分类");
        }
    }

    private void validateValidity(CreateTemplateDTO dto) {
        if (dto.getValidMode() == null) {
            throw new ParamException("必须指定有效期模式");
        }
        if (dto.getValidMode() == ValidMode.FIXED) {
            if (dto.getValidFrom() == null || dto.getValidTo() == null) {
                throw new ParamException("固定有效期必须指定起止时间");
            }
            if (!dto.getValidFrom().isBefore(dto.getValidTo())) {
                throw new ParamException("有效期开始时间必须早于结束时间");
            }
        } else if (dto.getValidMode() == ValidMode.RELATIVE) {
            if (dto.getValidHours() == null || dto.getValidHours() <= 0) {
                throw new ParamException("领取后有效小时数必须大于 0");
            }
        } else {
            throw new ParamException("未知的有效期模式：" + dto.getValidMode());
        }
    }

    private void validateInflation(CreateTemplateDTO dto) {
        long face = Money.toCents(dto.getFaceValue());
        long max = Money.toCents(dto.getInflateMax());
        if (max <= face) {
            throw new ParamException("膨胀上限必须高于基础面额");
        }
        int mode = dto.getInflateMode() == null ? InflateMode.RANDOM : dto.getInflateMode();
        if (mode == InflateMode.TASK) {
            if (dto.getInflateTaskRules() == null || dto.getInflateTaskRules().isEmpty()) {
                throw new ParamException("任务模式至少要配置一个任务");
            }
            dto.getInflateTaskRules()
                    .forEach(
                            (task, yuan) -> {
                                if (task == null
                                        || task.trim().isEmpty()
                                        || yuan == null
                                        || Money.toCents(yuan) <= 0) {
                                    throw new ParamException("任务增幅必须大于 0：" + task);
                                }
                            });
        } else if (mode == InflateMode.RANDOM) {
            long minStep = Money.toCents(dto.getInflateMinStep());
            long maxStep = Money.toCents(dto.getInflateMaxStep());
            if (minStep <= 0 || maxStep < minStep) {
                throw new ParamException("膨胀区间必须满足 0 < 下限 ≤ 上限");
            }
        } else {
            throw new ParamException("未知的膨胀模式：" + mode);
        }
        if (dto.getInflateTimes() == null || dto.getInflateTimes() <= 0) {
            throw new ParamException("单券膨胀次数必须大于 0");
        }
        if (dto.getInflateValidHours() == null || dto.getInflateValidHours() <= 0) {
            throw new ParamException("膨胀后有效小时数必须大于 0");
        }
    }
}
