package elm.coupon.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.common.UserContext;
import elm.common.exception.ParamException;
import elm.coupon.constant.CouponStatus;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.service.CouponQueryService;
import elm.coupon.vo.CouponVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 我的红包。一次把用户的券全取出来，在内存里按展示状态分 Tab—— 每人至多几十张，省掉三套带 OR 的查询条件，惰性过期的判定也只写一处（CouponVO.displayStatus）。
 */
@Service
@RequiredArgsConstructor
public class CouponQueryServiceImpl implements CouponQueryService {

    private final CouponMapper couponMapper;

    private final CouponTemplateMapper templateMapper;

    private final Clock clock;

    @Override
    public List<CouponVO> listMine(String tab) {
        int wanted = statusOf(tab);
        LocalDateTime now = LocalDateTime.now(clock);

        List<Coupon> coupons =
                couponMapper.selectList(
                        new LambdaQueryWrapper<Coupon>()
                                .eq(Coupon::getUserId, UserContext.getCurrentId()));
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

        // 待使用按"即将过期"升序，先到期的排前面；其余按到期时间降序
        Comparator<Coupon> order =
                wanted == CouponStatus.UNUSED
                        ? Comparator.comparing(Coupon::getValidTo)
                        : Comparator.comparing(Coupon::getValidTo).reversed();

        return coupons.stream()
                .filter(c -> templates.containsKey(c.getTemplateId()))
                .filter(c -> CouponVO.displayStatus(c, now) == wanted)
                .sorted(order)
                .map(c -> CouponVO.from(c, templates.get(c.getTemplateId()), now))
                .collect(Collectors.toList());
    }

    private static int statusOf(String tab) {
        if (tab == null || tab.trim().isEmpty() || TAB_UNUSED.equals(tab)) {
            return CouponStatus.UNUSED;
        }
        if (TAB_USED.equals(tab)) {
            return CouponStatus.USED;
        }
        if (TAB_EXPIRED.equals(tab)) {
            return CouponStatus.EXPIRED;
        }
        throw new ParamException("未知的 tab：" + tab + "，可选 unused / used / expired");
    }
}
