package elm.service;

import elm.common.PageResult;
import elm.coupon.vo.CouponOptionVO;
import elm.dto.CreateOrderDTO;
import elm.dto.OrderQuery;
import elm.vo.OrderDetailVO;
import elm.vo.OrderVO;

import java.util.List;

/**
 * 订单服务。
 *
 * 阶段一只做「创建、状态查询、列表」三项，不做取消订单——
 * 作业 §四 阶段一订单模块未列取消，留到第二周需求变更时再加。
 *
 * 所有方法的用户身份均取自 BaseContext。
 */
public interface OrderService {

    /**
     * 下单。只结算购物车里属于 dto.shopId 的行，并只清空该店铺的购物车。
     * 订单与明细在同一事务中落库，任一步失败全部回滚。
     */
    OrderVO create(CreateOrderDTO dto);

    /**
     * 分页查询当前用户的订单，可按状态与店铺过滤。
     *
     * 返回 PageResult 而不是 MyBatis-Plus 的 Page：Page 会把 orders、
     * optimizeCountSql 这些内部字段一起序列化出去，且与商品模块的分页结构不一致，
     * 前端要适配两种形状。
     */
    PageResult<OrderVO> pageByUser(OrderQuery query);

    /**
     * 查询订单详情（含明细）。只能查自己的订单。
     */
    OrderDetailVO getDetail(Long orderId);

    /**
     * 下单前：当前用户购物车中该店铺的商品，配合名下红包，给出每张券可否使用、优惠多少。
     * 可用的按优惠额降序排在前，不可用的带原因排在后。
     */
    List<CouponOptionVO> couponOptions(Long shopId);
}
