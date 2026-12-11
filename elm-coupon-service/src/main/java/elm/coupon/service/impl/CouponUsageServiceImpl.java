package elm.coupon.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.common.UserContext;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.coupon.constant.CouponAction;
import elm.coupon.constant.CouponStatus;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.model.CouponOption;
import elm.coupon.model.Evaluation;
import elm.coupon.model.OrderSnapshot;
import elm.coupon.policy.CostShare;
import elm.coupon.policy.CostSharePolicy;
import elm.coupon.rule.CouponRuleRegistry;
import elm.coupon.service.CouponUsageService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 下单时的红包评估、推荐与核销。
 *
 * <p>分两层检查：状态、有效期、店铺范围这些"所有类型都一样"的在本类； 门槛与优惠算法交给对应的 CouponRule。新增类型不用改本类。
 */
@Service
@RequiredArgsConstructor
public class CouponUsageServiceImpl implements CouponUsageService {

    private final CouponMapper couponMapper;

    private final CouponTemplateMapper templateMapper;

    private final CouponLogMapper logMapper;

    private final CouponRuleRegistry ruleRegistry;

    private final CostSharePolicy costSharePolicy;

    private final Clock clock;

    @Override
    public List<CouponOption> listOptions(OrderSnapshot order) {
        List<Coupon> coupons =
                couponMapper.selectList(
                        new LambdaQueryWrapper<Coupon>()
                                .eq(Coupon::getUserId, UserContext.getCurrentId())
                                .eq(Coupon::getStatus, CouponStatus.UNUSED));
        if (coupons.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, CouponTemplate> templates =
                templateMapper
                        .selectBatchIds(
                                coupons.stream()
                                        .map(Coupon::getTemplateId)
                                        .distinct()
                                        .collect(Collectors.toList()))
                        .stream()
                        .collect(Collectors.toMap(CouponTemplate::getId, Function.identity()));

        LocalDateTime now = LocalDateTime.now(clock);
        List<CouponOption> options = new ArrayList<>();
        for (Coupon coupon : coupons) {
            CouponTemplate template = templates.get(coupon.getTemplateId());
            if (template != null) {
                options.add(
                        new CouponOption(
                                coupon, template, evaluateOne(coupon, template, order, now)));
            }
        }
        // 可用的按优惠额降序排前面；不可用的保留在后面，前端置灰并展示原因
        options.sort(
                Comparator.comparing(CouponOption::isUsable)
                        .reversed()
                        .thenComparing(
                                Comparator.comparingLong(CouponOption::getDiscount).reversed()));
        return options;
    }

    @Override
    public Optional<CouponOption> recommend(OrderSnapshot order) {
        return listOptions(order).stream().filter(CouponOption::isUsable).findFirst();
    }

    @Override
    public CouponOption evaluate(String couponCode, OrderSnapshot order) {
        Coupon coupon =
                couponMapper.selectOne(
                        new LambdaQueryWrapper<Coupon>().eq(Coupon::getCode, couponCode));
        if (coupon == null) {
            throw new NotFoundException("红包不存在");
        }
        if (!coupon.getUserId().equals(UserContext.getCurrentId())) {
            throw new ForbiddenException("无权使用他人的红包");
        }
        CouponTemplate template = templateMapper.selectById(coupon.getTemplateId());
        if (template == null) {
            throw new NotFoundException("红包模板不存在");
        }
        Evaluation evaluation = evaluateOne(coupon, template, order, LocalDateTime.now(clock));
        if (!evaluation.isUsable()) {
            throw new BusinessException(evaluation.getReason());
        }
        return new CouponOption(coupon, template, evaluation);
    }

    @Override
    @Transactional
    public void release(String couponCode, Long orderId) {
        releaseCoupon(requireUsedCoupon(couponCode, orderId), orderId);
    }

    @Override
    @Transactional
    public boolean releaseAfterRefund(String couponCode, Long orderId) {
        Coupon coupon = requireUsedCoupon(couponCode, orderId);
        if (LocalDateTime.now(clock).isAfter(coupon.getValidTo())) {
            return false;
        }
        releaseCoupon(coupon, orderId);
        return true;
    }

    private Coupon requireUsedCoupon(String couponCode, Long orderId) {
        Coupon coupon =
                couponMapper.selectOne(
                        new LambdaQueryWrapper<Coupon>().eq(Coupon::getCode, couponCode));
        if (coupon == null) {
            throw new NotFoundException("红包不存在");
        }
        // 只退这张订单核销的券：防止用别的订单号把已用券"洗"回来
        if (coupon.getStatus() != CouponStatus.USED || !orderId.equals(coupon.getOrderId())) {
            throw new BusinessException("红包不是由该订单核销的，不能退回");
        }
        return coupon;
    }

    private void releaseCoupon(Coupon coupon, Long orderId) {
        coupon.setStatus(CouponStatus.UNUSED);
        coupon.setOrderId(null);
        if (couponMapper.updateById(coupon) == 0) {
            throw new BusinessException("红包状态已变化，请刷新后重试");
        }

        CouponLog log = new CouponLog();
        log.setCouponId(coupon.getId());
        log.setCouponCode(coupon.getCode());
        log.setUserId(coupon.getUserId());
        log.setAction(CouponAction.RELEASE);
        log.setAmountBefore(0L);
        log.setAmountAfter(coupon.getFaceValue());
        log.setSource("ORDER:" + orderId);
        logMapper.insert(log);
    }

    @Override
    @Transactional
    public long use(String couponCode, OrderSnapshot order, Long orderId) {
        CouponOption option = evaluate(couponCode, order);
        Coupon coupon = option.getCoupon();
        long before = coupon.getFaceValue();

        coupon.setStatus(CouponStatus.USED);
        coupon.setOrderId(orderId);
        // updateById 带 version 条件；并发下另一次核销先写入，这里就更新不到任何行
        if (couponMapper.updateById(coupon) == 0) {
            throw new BusinessException("红包已被使用");
        }

        long discount = option.getDiscount();
        // CR-1：出资拆分交给策略，这里只记结果
        CostShare share = costSharePolicy.split(discount);
        CouponLog log = new CouponLog();
        log.setCouponId(coupon.getId());
        log.setCouponCode(coupon.getCode());
        log.setUserId(coupon.getUserId());
        log.setAction(CouponAction.USE);
        log.setAmountBefore(before);
        log.setAmountAfter(0L);
        log.setPlatformShare(share.getPlatform());
        log.setMerchantShare(share.getMerchant());
        log.setSource("ORDER:" + orderId);
        logMapper.insert(log);
        return discount;
    }

    // ---------------- 内部 ----------------

    /** 公共检查 → 类型规则。返回的原因是给用户看的 */
    private Evaluation evaluateOne(
            Coupon coupon, CouponTemplate template, OrderSnapshot order, LocalDateTime now) {
        if (coupon.getStatus() == CouponStatus.USED) {
            return Evaluation.unusable("红包已使用");
        }
        if (coupon.getStatus() != CouponStatus.UNUSED) {
            return Evaluation.unusable("红包已失效");
        }
        if (now.isBefore(coupon.getValidFrom())) {
            return Evaluation.unusable("红包未到可用时间");
        }
        if (now.isAfter(coupon.getValidTo())) {
            return Evaluation.unusable("红包已过期");
        }
        if (template.getShopId() != null && !template.getShopId().equals(order.getShopId())) {
            return Evaluation.unusable("不支持该店铺");
        }
        Evaluation evaluation =
                ruleRegistry
                        .forType(template.getType())
                        .evaluate(template, coupon.getFaceValue(), order);
        if (!evaluation.isUsable()) {
            return evaluation;
        }
        // 规则实现都应已封顶，这里是最后一道保险：按作用对象封顶，绝不倒找
        if (evaluation.getTarget() == Evaluation.Target.DELIVERY) {
            return evaluation.getDiscount() > order.getDeliveryFee()
                    ? Evaluation.usableOnDelivery(order.getDeliveryFee())
                    : evaluation;
        }
        return evaluation.getDiscount() > order.getItemsTotal()
                ? Evaluation.usable(order.getItemsTotal())
                : evaluation;
    }
}
