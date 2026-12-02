package elm.coupon.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.coupon.constant.CouponStatus;
import elm.coupon.entity.Coupon;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.port.CustomerActivityPort;
import elm.coupon.service.CouponGrantService;
import elm.coupon.service.CouponRecallService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * CR-6 过期召回实现。
 *
 * <p>候选人从 requestId 前缀认：新人券是 REGISTER:{userId}:{templateId}，回归券是 RECALL:{userId}。
 * 不加表不加列，防重发靠幂等键。"是否下过单"问端口，本模块不碰订单表。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CouponRecallServiceImpl implements CouponRecallService {

    private static final String NEWCOMER_PREFIX = "REGISTER:";
    private static final String RECALL_PREFIX = "RECALL:";

    private final CouponMapper couponMapper;

    private final CouponGrantService grantService;

    private final CustomerActivityPort customerActivity;

    /** 回归红包模板 id，为空则不召回 */
    @Value("${elm.coupon.recall.template-id:#{null}}")
    private Long recallTemplateId;

    /** 新人红包全部过期后再等几天才召回 */
    @Value("${elm.coupon.recall.days-after-expiry:7}")
    private int daysAfterExpiry = 7;

    private final Clock clock;

    public void setRecallTemplateId(Long recallTemplateId) {
        this.recallTemplateId = recallTemplateId;
    }

    public void setDaysAfterExpiry(int daysAfterExpiry) {
        this.daysAfterExpiry = daysAfterExpiry;
    }

    @Override
    public int recallExpiredNewcomers() {
        if (recallTemplateId == null) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime cutoff = now.minusDays(daysAfterExpiry);

        // 一次把新人券和回归券都取出来，按人分组；召回是低频任务，不追求逐人查询
        List<Coupon> tracked =
                couponMapper.selectList(
                        new LambdaQueryWrapper<Coupon>()
                                .and(
                                        w ->
                                                w.likeRight(Coupon::getRequestId, NEWCOMER_PREFIX)
                                                        .or()
                                                        .likeRight(
                                                                Coupon::getRequestId,
                                                                RECALL_PREFIX)));
        Map<Long, List<Coupon>> byUser =
                tracked.stream().collect(Collectors.groupingBy(Coupon::getUserId));

        int recalled = 0;
        for (Map.Entry<Long, List<Coupon>> entry : byUser.entrySet()) {
            Long userId = entry.getKey();
            if (!eligible(entry.getValue(), cutoff)) {
                continue;
            }
            if (customerActivity.hasOrders(userId)) {
                continue;
            }
            try {
                grantService.grantTo(userId, recallTemplateId, RECALL_PREFIX + userId, "RECALL");
                recalled++;
            } catch (RuntimeException e) {
                // 一个人发失败（比如回归模板抢完了）不该让整批停下
                log.warn("回归红包发放失败 userId={} reason={}", userId, e.getMessage());
            }
        }
        return recalled;
    }

    /** 有新人券、没有回归券、且所有新人券都在 cutoff 之前过期（未使用）。 只要有一张新人券还没过期，就还在正常有效期里，不该召回。 */
    private static boolean eligible(List<Coupon> coupons, LocalDateTime cutoff) {
        boolean hasNewcomer = false;
        for (Coupon c : coupons) {
            if (c.getRequestId().startsWith(RECALL_PREFIX)) {
                return false;
            }
            hasNewcomer = true;
            if (c.getStatus() == CouponStatus.USED) {
                return false;
            }
            if (c.getValidTo().isAfter(cutoff)) {
                return false;
            }
        }
        return hasNewcomer;
    }
}
