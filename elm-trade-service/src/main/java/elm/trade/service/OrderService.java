package elm.trade.service;

import elm.api.dto.CouponOptionDTO;
import elm.common.PageResult;
import elm.trade.dto.CreateOrderDTO;
import elm.trade.dto.OrderQuery;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderVO;

import java.util.List;

/** 顾客和商家的订单操作。当前顾客身份由请求上下文提供。 */
public interface OrderService {

    /** 下单。只结算购物车里属于 dto.shopId 的行，并只清空该店铺的购物车。 订单与明细在同一事务中落库，任一步失败全部回滚。 */
    OrderVO create(CreateOrderDTO dto);

    /** 分页查询当前用户的订单，可按状态与店铺过滤。 */
    PageResult<OrderVO> pageByUser(OrderQuery query);

    /** 查询订单详情（含明细）。只能查自己的订单。 */
    OrderDetailVO getDetail(Long orderId);

    /** 下单前：当前用户购物车中该店铺的商品，配合名下红包，给出每张券可否使用、优惠多少。 */
    List<CouponOptionDTO> couponOptions(Long shopId);

    /** 顾客取消订单（CR-9）：只有待派送可取消；回补菜品库存、退回红包，同一事务。 */
    void confirm(Long orderId);

    void cancel(Long orderId, String reason);

    /** 商家侧订单列表：按店铺查订单。 */
    PageResult<OrderVO> pageByShop(Long merchantId, Long shopId, OrderQuery query);

    /** 商家派送订单。 */
    void dispatch(Long merchantId, Long orderId);

    /** 商家完成订单。 */
    void complete(Long merchantId, Long orderId);
}
