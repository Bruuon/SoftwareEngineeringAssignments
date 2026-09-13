package elm.coupon.service;

import elm.coupon.vo.CouponVO;

import java.util.List;

/**
 * 我的红包。三个 Tab：待使用 / 已使用 / 已失效。
 *
 * 过期采用惰性判定：不跑定时任务，查询时按 validTo 归类。
 * 「已失效」= 库里已标过期 或 待使用但 validTo 已过。
 */
public interface CouponQueryService {

    String TAB_UNUSED = "unused";
    String TAB_USED = "used";
    String TAB_EXPIRED = "expired";

    /**
     * @param tab unused / used / expired，为空按 unused
     *            待使用按"即将过期"升序；其余按到期时间降序
     * @throws elm.common.exception.ParamException tab 不认识
     */
    List<CouponVO> listMine(String tab);
}
