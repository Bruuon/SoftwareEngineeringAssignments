package elm.coupon.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.common.BaseContext;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.coupon.constant.CouponAction;
import elm.coupon.constant.CouponStatus;
import elm.coupon.constant.TemplateStatus;
import elm.coupon.constant.ValidMode;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponLog;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.CouponGrantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 发放实现。
 *
 * 顺序固定为：幂等检查 → 模板可发校验 → 限领校验 → 原子扣库存 → 建券 → 写流水。
 * 「绝不超发」靠 decrementStock 的 WHERE remaining_stock > 0，数据库层面保证；
 * 扣减与建券在同一事务里，建券失败库存自动回滚。
 */
@Service
public class CouponGrantServiceImpl implements CouponGrantService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final int CODE_LENGTH = 20;
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    private CouponTemplateMapper templateMapper;

    @Autowired
    private CouponMapper couponMapper;

    @Autowired
    private CouponLogMapper logMapper;

    /** 有效期计算依赖"现在"，可替换的时钟让测试能钉死时间 */
    private Clock clock = Clock.systemDefaultZone();

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Coupon claim(Long templateId, String requestId) {
        return grantTo(BaseContext.getCurrentId(), templateId, requestId, "CLAIM");
    }

    @Override
    @Transactional
    public Coupon grantTo(Long userId, Long templateId, String requestId, String source) {
        // 幂等：同一 requestId 重放直接返回上次的结果，不产生任何副作用
        Coupon existing = couponMapper.selectOne(
                new LambdaQueryWrapper<Coupon>().eq(Coupon::getRequestId, requestId));
        if (existing != null) {
            return existing;
        }

        CouponTemplate template = templateMapper.selectById(templateId);
        if (template == null) {
            throw new NotFoundException("红包模板不存在");
        }
        // 截断到秒：MySQL DATETIME 对小数秒是四舍五入，10:00:00.7 存进去会变成 10:00:01，
        // 紧接着评估时 now 还是 10:00:00.9，券就"未到可用时间"了
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        requireGrantable(template, now);
        requireUnderLimit(userId, template);

        // 原子扣库存：WHERE remaining_stock > 0，并发下不会扣成负数
        if (templateMapper.decrementStock(templateId) == 0) {
            throw new BusinessException("已抢完");
        }

        Coupon coupon = new Coupon();
        coupon.setCode(randomCode());
        coupon.setTemplateId(templateId);
        coupon.setUserId(userId);
        coupon.setRequestId(requestId);
        coupon.setFaceValue(template.getFaceValue());
        coupon.setStatus(CouponStatus.UNUSED);
        coupon.setInflateCount(0);
        if (template.getValidMode() == ValidMode.FIXED) {
            coupon.setValidFrom(template.getValidFrom());
            coupon.setValidTo(template.getValidTo());
        } else {
            coupon.setValidFrom(now);
            coupon.setValidTo(now.plusHours(template.getValidHours()));
        }
        couponMapper.insert(coupon);

        writeLog(coupon, CouponAction.GRANT, 0L, coupon.getFaceValue(), source);
        return coupon;
    }

    // ---------------- 校验 ----------------

    private void requireGrantable(CouponTemplate template, LocalDateTime now) {
        if (template.getStatus() != TemplateStatus.ACTIVE) {
            throw new BusinessException("红包活动未开始或已暂停");
        }
        if (template.getValidMode() == ValidMode.FIXED && now.isAfter(template.getValidTo())) {
            throw new BusinessException("红包活动已结束");
        }
    }

    private void requireUnderLimit(Long userId, CouponTemplate template) {
        int owned = couponMapper.selectCount(
                new LambdaQueryWrapper<Coupon>()
                        .eq(Coupon::getUserId, userId)
                        .eq(Coupon::getTemplateId, template.getId()));
        if (owned >= template.getPerUserLimit()) {
            throw new BusinessException("已达领取上限");
        }
    }

    // ---------------- 内部 ----------------

    private void writeLog(Coupon coupon, String action, long before, long after, String source) {
        CouponLog log = new CouponLog();
        log.setCouponId(coupon.getId());
        log.setCouponCode(coupon.getCode());
        log.setUserId(coupon.getUserId());
        log.setAction(action);
        log.setAmountBefore(before);
        log.setAmountAfter(after);
        log.setPlatformShare(0L);
        log.setMerchantShare(0L);
        log.setSource(source);
        logMapper.insert(log);
    }

    /** 20 位随机券码，去掉 0/O/1/l/I 这类易混字符 */
    private static String randomCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }
}
