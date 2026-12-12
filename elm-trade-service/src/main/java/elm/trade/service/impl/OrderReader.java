package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.api.client.ShopClient;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.OrderStatus;
import elm.common.PageResult;
import elm.trade.domain.PaymentMethod;
import elm.trade.dto.OrderQuery;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.entity.OrderRefund;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.mapper.OrderRefundMapper;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderItemVO;
import elm.trade.vo.OrderVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderReader {

    private final OrderMapper orders;
    private final OrderDetailMapper details;
    private final ShopClient shops;
    private final OrderRefundMapper refunds;

    PageResult<OrderVO> forUser(Long userId, OrderQuery query) {
        LambdaQueryWrapper<Order> filter =
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getUserId, userId)
                        .eq(query.getShopId() != null, Order::getShopId, query.getShopId());
        return page(filter, query);
    }

    PageResult<OrderVO> forShop(Long shopId, OrderQuery query) {
        return page(new LambdaQueryWrapper<Order>().eq(Order::getShopId, shopId), query);
    }

    private PageResult<OrderVO> page(LambdaQueryWrapper<Order> filter, OrderQuery query) {
        query.normalize();
        filter.eq(query.getStatus() != null, Order::getStatus, query.getStatus())
                .orderByDesc(Order::getCreatedAt, Order::getId);
        if (query.getOrderNo() != null && !query.getOrderNo().isBlank()) {
            filter.eq(Order::getOrderNo, query.getOrderNo().strip());
        }
        if (query.getRefundStatus() != null) {
            filter.apply("EXISTS (SELECT 1 FROM order_refunds r WHERE r.order_id = orders.id AND r.status = {0})",
                    query.getRefundStatus().name());
        }
        Page<Order> page =
                orders.selectPage(new Page<>(query.getPage(), query.getPageSize()), filter);
        List<Long> orderIds = page.getRecords().stream().map(Order::getId).toList();
        Map<Long, OrderRefund> refundByOrder = orderIds.isEmpty() ? Map.of()
                : refunds.selectBatchIds(orderIds).stream()
                        .collect(Collectors.toMap(OrderRefund::getOrderId, Function.identity()));
        List<OrderVO> records = new ArrayList<>();
        Map<Long, String> names = new HashMap<>();
        for (Order order : page.getRecords()) {
            String name = names.computeIfAbsent(order.getShopId(), this::shopName);
            OrderVO summary = summary(order, name);
            attachRefund(summary, order, refundByOrder.get(order.getId()));
            records.add(summary);
        }
        return new PageResult<>(
                records, page.getTotal(), (int) page.getCurrent(), (int) page.getSize());
    }

    String shopName(Long shopId) {
        ShopTradeSnapshotDTO shop = shops.shop(shopId);
        return shop == null ? null : shop.getShopName();
    }

    OrderDetailVO withDetails(Order order) {
        OrderDetailVO result = new OrderDetailVO();
        copy(order, shopName(order.getShopId()), result);
        attachRefund(result, order, refunds.selectById(order.getId()));
        result.setDetails(items(order.getId()));
        return result;
    }

    List<OrderItemVO> items(Long orderId) {
        List<OrderDetail> rows =
                details.selectList(
                        new LambdaQueryWrapper<OrderDetail>()
                                .eq(OrderDetail::getOrderId, orderId));
        return rows.stream().map(OrderReader::item).toList();
    }

    static boolean eligibleForRefund(Order order) {
        Integer status = order.getStatus();
        return status != null
                && (status == OrderStatus.DISPATCHED || status == OrderStatus.COMPLETED)
                && order.getPaidAt() != null && PaymentMethod.supportsRefund(order.getPaymentMethod());
    }

    private static void attachRefund(OrderVO summary, Order order, OrderRefund refund) {
        summary.setRefundStatus(refund == null ? null : refund.getStatus());
        summary.setCanApplyRefund(refund == null && eligibleForRefund(order));
    }

    static OrderVO summary(Order order, String shopName) {
        OrderVO result = new OrderVO();
        copy(order, shopName, result);
        return result;
    }

    private static void copy(Order order, String shopName, OrderVO vo) {
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setShopId(order.getShopId());
        vo.setShopName(shopName);
        vo.setStatus(order.getStatus());
        vo.setPaymentMethod(order.getPaymentMethod());
        vo.setPaidAt(order.getPaidAt());
        vo.setDispatchedAt(order.getDispatchedAt());
        vo.setCompletedAt(order.getCompletedAt());
        vo.setAmount(order.getAmount());
        vo.setCouponCode(order.getCouponCode());
        vo.setDiscountAmount(order.getDiscountAmount());
        vo.setDeliveryFee(order.getDeliveryFee());
        vo.setPointCount(order.getPointCount());
        vo.setPointDiscountAmount(order.getPointDiscountAmount());
        vo.setPayableAmount(order.getPayableAmount());
        vo.setRemark(order.getRemark());
        vo.setConsignee(order.getConsignee());
        vo.setPhone(order.getPhone());
        vo.setRegion(order.getRegion());
        vo.setAddressDetail(order.getAddressDetail());
        vo.setCreatedAt(order.getCreatedAt());
    }

    private static OrderItemVO item(OrderDetail detail) {
        OrderItemVO vo = new OrderItemVO();
        vo.setId(detail.getId());
        vo.setItemType(detail.getItemType());
        vo.setDishId(detail.getDishId());
        vo.setSetmealId(detail.getSetmealId());
        vo.setItemName(detail.getItemName());
        vo.setItemImage(detail.getItemImage());
        vo.setDishFlavor(detail.getDishFlavor());
        vo.setUnitPrice(detail.getUnitPrice());
        vo.setQuantity(detail.getQuantity());
        vo.setAmount(detail.getAmount());
        return vo;
    }
}
