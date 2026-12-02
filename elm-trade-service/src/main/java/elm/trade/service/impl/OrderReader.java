package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.api.client.ShopClient;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.PageResult;
import elm.trade.dto.OrderQuery;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.vo.OrderDetailVO;
import elm.trade.vo.OrderItemVO;
import elm.trade.vo.OrderVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OrderReader {

    private final OrderMapper orders;
    private final OrderDetailMapper details;
    private final ShopClient shops;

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
                .orderByDesc(Order::getCreatedAt);
        Page<Order> page =
                orders.selectPage(new Page<>(query.getPage(), query.getPageSize()), filter);
        List<OrderVO> records = new ArrayList<>();
        Map<Long, String> names = new HashMap<>();
        for (Order order : page.getRecords()) {
            String name = names.computeIfAbsent(order.getShopId(), this::shopName);
            records.add(summary(order, name));
        }
        return new PageResult<>(
                records, page.getTotal(), (int) page.getCurrent(), (int) page.getSize());
    }

    private String shopName(Long shopId) {
        ShopTradeSnapshotDTO shop = shops.shop(shopId);
        return shop == null ? null : shop.getShopName();
    }

    OrderDetailVO withDetails(Order order) {
        OrderDetailVO result = new OrderDetailVO();
        copy(order, shopName(order.getShopId()), result);
        List<OrderDetail> rows =
                details.selectList(
                        new LambdaQueryWrapper<OrderDetail>()
                                .eq(OrderDetail::getOrderId, order.getId()));
        result.setDetails(rows.stream().map(OrderReader::item).toList());
        return result;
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
        vo.setAmount(order.getAmount());
        vo.setCouponCode(order.getCouponCode());
        vo.setDiscountAmount(order.getDiscountAmount());
        vo.setDeliveryFee(order.getDeliveryFee());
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
