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
import elm.coupon.inflate.InflateStrategyRegistry;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.CouponInflateService;
import elm.coupon.support.Money;
import elm.coupon.vo.InflateResultVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 膨胀实现。
 *
 * <p>面额由服务端决定：随机增幅来自模板配置的区间，前端连传面额的字段都没有。 幂等靠流水：source 里记着 requestId，重放先查它。 并发靠乐观锁：与核销共用
 * Coupon.version，同时只有一次 updateById 能命中。 有效期只缩不延：取原到期时间与"现在 + 膨后有效期"的较早者。
 */
@Service
@RequiredArgsConstructor
public class CouponInflateServiceImpl implements CouponInflateService {

    private static final String SOURCE_PREFIX = "INFLATE:";

    private final CouponMapper couponMapper;

    private final CouponTemplateMapper templateMapper;

    private final CouponLogMapper logMapper;

    private final Clock clock;

    private final InflateStrategyRegistry strategies;

    @Override
    @Transactional
    public InflateResultVO inflate(String couponCode, String requestId) {
        return inflate(couponCode, requestId, null);
    }

    @Override
    @Transactional
    public InflateResultVO inflate(String couponCode, String requestId, String taskType) {
        Coupon coupon =
                couponMapper.selectOne(
                        new LambdaQueryWrapper<Coupon>().eq(Coupon::getCode, couponCode));
        if (coupon == null) {
            throw new NotFoundException("红包不存在");
        }
        if (!coupon.getUserId().equals(UserContext.getCurrentId())) {
            throw new ForbiddenException("无权操作他人的红包");
        }
        CouponTemplate template = templateMapper.selectById(coupon.getTemplateId());
        if (template == null) {
            throw new NotFoundException("红包模板不存在");
        }

        // 幂等：同一 requestId 重放，把上次的结果原样还回去，不再膨胀
        String source = SOURCE_PREFIX + requestId;
        CouponLog prior =
                logMapper.selectOne(
                        new LambdaQueryWrapper<CouponLog>()
                                .eq(CouponLog::getCouponId, coupon.getId())
                                .eq(CouponLog::getAction, CouponAction.INFLATE)
                                .eq(CouponLog::getSource, source));
        if (prior != null) {
            InflateResultVO replay =
                    result(coupon, template, prior.getAmountBefore(), prior.getAmountAfter());
            replay.setTaskType(prior.getTaskType());
            return replay;
        }

        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        requireInflatable(coupon, template, now);

        long before = coupon.getFaceValue();
        // "涨多少"由模式决定：随机取区间，任务取配置；其余规则两种模式共用
        int mode =
                template.getInflateMode() == null
                        ? elm.coupon.constant.InflateMode.RANDOM
                        : template.getInflateMode();
        String task = taskType == null ? null : taskType.trim();
        long delta = strategies.forMode(mode).increment(template, coupon, task);
        // 一分钱都不能超上限
        long after = Math.min(before + delta, template.getInflateMax());

        coupon.setFaceValue(after);
        coupon.setInflateCount(coupon.getInflateCount() + 1);
        // 只缩不延：原本只剩两小时的券，不能因为膨胀一下变成 24 小时
        LocalDateTime shortened = now.plusHours(template.getInflateValidHours());
        if (shortened.isBefore(coupon.getValidTo())) {
            coupon.setValidTo(shortened);
        }
        if (couponMapper.updateById(coupon) == 0) {
            throw new BusinessException("膨胀正在处理，请刷新后重试");
        }

        CouponLog log = new CouponLog();
        log.setCouponId(coupon.getId());
        log.setCouponCode(coupon.getCode());
        log.setUserId(coupon.getUserId());
        log.setAction(CouponAction.INFLATE);
        log.setAmountBefore(before);
        log.setAmountAfter(after);
        log.setPlatformShare(0L);
        log.setMerchantShare(0L);
        log.setSource(source);
        log.setTaskType(mode == elm.coupon.constant.InflateMode.TASK ? task : null);
        logMapper.insert(log);

        InflateResultVO vo = result(coupon, template, before, after);
        vo.setTaskType(log.getTaskType());
        return vo;
    }

    private void requireInflatable(Coupon coupon, CouponTemplate template, LocalDateTime now) {
        if (!Boolean.TRUE.equals(template.getInflatable())) {
            throw new BusinessException("该红包不可膨胀");
        }
        if (coupon.getStatus() != CouponStatus.UNUSED) {
            throw new BusinessException("红包已使用或已失效");
        }
        if (now.isAfter(coupon.getValidTo())) {
            throw new BusinessException("红包已过期");
        }
        if (coupon.getInflateCount() >= template.getInflateTimes()) {
            throw new BusinessException("膨胀次数已用完");
        }
        if (coupon.getFaceValue() >= template.getInflateMax()) {
            throw new BusinessException("已达膨胀上限");
        }
    }

    private static InflateResultVO result(
            Coupon coupon, CouponTemplate template, long before, long after) {
        InflateResultVO vo = new InflateResultVO();
        vo.setCode(coupon.getCode());
        vo.setBefore(Money.toYuan(before));
        vo.setAfter(Money.toYuan(after));
        vo.setDelta(Money.toYuan(after - before));
        vo.setValidTo(coupon.getValidTo());
        vo.setRemainingTimes(Math.max(0, template.getInflateTimes() - coupon.getInflateCount()));
        vo.setReachedMax(after >= template.getInflateMax());
        return vo;
    }
}
