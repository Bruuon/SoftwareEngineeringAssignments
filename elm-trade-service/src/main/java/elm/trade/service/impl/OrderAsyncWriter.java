package elm.trade.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.api.client.ShopClient;
import elm.common.ItemType;
import elm.common.OrderStatus;
import elm.common.event.OrderCreatedEvent;
import elm.trade.entity.Order;
import elm.trade.entity.OrderDetail;
import elm.trade.mapper.OrderDetailMapper;
import elm.trade.mapper.OrderMapper;
import elm.trade.service.OrderPendingStore;
import elm.trade.service.StockReservation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 订单创建事件的消费端：把订单主表与明细异步写入 MySQL，并扣减数据库库存。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderAsyncWriter {

    private final OrderMapper orders;
    private final OrderDetailMapper details;
    private final ShopClient shopClient;
    private final StockReservation stockReservation;
    private final OrderPendingStore pendingStore;
    private final OrderCompensation compensation;
    private final OrderQueryCache orderCache;
    private final MerchantOrderListCache merchantOrderListCache;

    @Transactional
    public void persist(OrderCreatedEvent event) {
        if (event == null || event.getOrderNo() == null) {
            return;
        }
        if (alreadyPersisted(event.getOrderNo())) {
            stockReservation.confirm(event.getReservationId());
            pendingStore.remove(event.getOrderId());
            return;
        }
        Order order = toOrder(event);
        if (pendingStore.isCancelled(event.getOrderNo())) {
            // 顾客在落库前已取消：不再写订单，直接退款退券并回补库存
            stockReservation.release(event.getReservationId());
            compensation.releaseBenefits(order);
            pendingStore.remove(order.getId());
            pendingStore.clearCancelled(event.getOrderNo());
            log.info("订单在落库前已取消，跳过写库 orderNo={}", event.getOrderNo());
            return;
        }

        orders.insert(order);
        List<OrderDetail> lines = new ArrayList<>();
        for (OrderCreatedEvent.Line line : event.getLines()) {
            OrderDetail detail = toDetail(line, order.getId());
            details.insert(detail);
            lines.add(detail);
        }

        boolean stockDeducted = false;
        try {
            deductDatabaseStock(event);
            stockDeducted = true;
        } catch (RuntimeException stockFailure) {
            // Redis 与数据库库存不一致：回补 Redis 并把订单置为已取消，资金原路退回
            log.warn("订单 {} 数据库库存扣减失败，回补并取消", event.getOrderNo(), stockFailure);
            stockReservation.restore(lines);
            cancelPersisted(order);
            compensation.releaseBenefits(order);
        }
        boolean confirmAfterCommit = stockDeducted;
        runAfterCommit(
                () -> {
                    if (confirmAfterCommit) {
                        stockReservation.confirm(event.getReservationId());
                    }
                    pendingStore.remove(order.getId());
                });
        orderCache.invalidateAfterCommit(order.getUserId(), order.getId());
        merchantOrderListCache.invalidateAfterCommit(order.getShopId());
    }

    private static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            action.run();
                        }
                    });
        } else {
            action.run();
        }
    }

    private boolean alreadyPersisted(String orderNo) {
        return orders.selectCount(
                        new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo))
                > 0;
    }

    private void deductDatabaseStock(OrderCreatedEvent event) {
        for (OrderCreatedEvent.Line line : event.getLines()) {
            if (Objects.equals(line.getItemType(), ItemType.DISH) && line.getDishId() != null) {
                shopClient.deductStock(line.getDishId(), line.getQuantity());
            }
        }
    }

    private void cancelPersisted(Order order) {
        Order changes = new Order();
        changes.setStatus(OrderStatus.CANCELLED);
        changes.setCancelledAt(LocalDateTime.now());
        changes.setCancelReason("库存不足");
        orders.update(
                changes,
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getId, order.getId())
                        .eq(Order::getStatus, order.getStatus()));
    }

    static Order toOrder(OrderCreatedEvent event) {
        Order order = new Order();
        order.setId(event.getOrderId());
        order.setOrderNo(event.getOrderNo());
        order.setUserId(event.getUserId());
        order.setShopId(event.getShopId());
        order.setAddressBookId(event.getAddressBookId());
        order.setStatus(event.getStatus());
        order.setPaymentMethod(event.getPaymentMethod());
        order.setAmount(event.getAmount());
        order.setCouponCode(event.getCouponCode());
        order.setDiscountAmount(event.getDiscountAmount());
        order.setDeliveryFee(event.getDeliveryFee());
        order.setPointCount(event.getPointCount());
        order.setPointDiscountAmount(event.getPointDiscountAmount());
        order.setPayableAmount(event.getPayableAmount());
        order.setRemark(event.getRemark());
        order.setConsignee(event.getConsignee());
        order.setPhone(event.getPhone());
        order.setRegion(event.getRegion());
        order.setAddressDetail(event.getAddressDetail());
        order.setPaidAt(parse(event.getPaidAt()));
        order.setCreatedAt(parse(event.getCreatedAt()));
        return order;
    }

    static OrderDetail toDetail(OrderCreatedEvent.Line line, Long orderId) {
        OrderDetail detail = new OrderDetail();
        detail.setOrderId(orderId);
        detail.setDishId(line.getDishId());
        detail.setSetmealId(line.getSetmealId());
        detail.setItemType(line.getItemType());
        detail.setItemName(line.getItemName());
        detail.setItemImage(line.getItemImage());
        detail.setDishFlavor(line.getDishFlavor());
        detail.setUnitPrice(line.getUnitPrice());
        detail.setQuantity(line.getQuantity());
        detail.setAmount(line.getAmount());
        return detail;
    }

    private static LocalDateTime parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
