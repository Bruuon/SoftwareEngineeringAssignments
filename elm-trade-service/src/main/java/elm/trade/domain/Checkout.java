package elm.trade.domain;

import elm.api.dto.ItemPriceSnapshotDTO;
import elm.api.dto.OrderSnapshotDTO;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.ItemType;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.trade.entity.OrderDetail;
import elm.trade.entity.ShoppingCartItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** 结算时保存商品名称和价格，向红包服务提交同一批明细的分类和金额。 */
public record Checkout(
        BigDecimal total,
        BigDecimal deliveryFee,
        List<OrderDetail> details,
        OrderSnapshotDTO snapshot) {

    public static Checkout price(
            Long shopId,
            ShopTradeSnapshotDTO shop,
            List<ShoppingCartItem> rows,
            Function<ShoppingCartItem, ItemPriceSnapshotDTO> findItem) {
        BigDecimal total = BigDecimal.ZERO;
        List<OrderDetail> details = new ArrayList<>();
        List<OrderSnapshotDTO.Line> lines = new ArrayList<>();
        for (ShoppingCartItem row : rows) {
            ItemPriceSnapshotDTO item = findItem.apply(row);
            if (item == null) {
                String type = Objects.equals(row.getItemType(), ItemType.DISH) ? "菜品" : "套餐";
                throw new NotFoundException(type + "不存在或已下架，无法下单");
            }
            OrderDetail detail = copyItem(row, item);
            details.add(detail);
            total = total.add(detail.getAmount());
            lines.add(new OrderSnapshotDTO.Line(item.getCategoryId(), cents(detail.getAmount())));
        }
        BigDecimal fee = scaled(shop == null ? null : shop.getDeliveryFee());
        OrderSnapshotDTO snapshot = new OrderSnapshotDTO(shopId, cents(total), lines);
        snapshot.setDeliveryFee(cents(fee));
        return new Checkout(scaled(total), fee, details, snapshot);
    }

    public void requireMinimum(BigDecimal minimum) {
        BigDecimal shortfall = scaled(minimum).subtract(total);
        if (shortfall.signum() > 0) {
            throw new BusinessException("未达起送价，还差 " + shortfall.toPlainString() + " 元");
        }
    }

    public BigDecimal payable(BigDecimal discount) {
        return scaled(total.add(deliveryFee).subtract(discount));
    }

    private static OrderDetail copyItem(ShoppingCartItem row, ItemPriceSnapshotDTO item) {
        OrderDetail detail = new OrderDetail();
        detail.setItemType(row.getItemType());
        detail.setDishId(row.getDishId());
        detail.setSetmealId(row.getSetmealId());
        detail.setDishFlavor(row.getDishFlavor());
        detail.setQuantity(row.getQuantity());
        detail.setItemName(item.getName());
        detail.setItemImage(item.getImage());
        detail.setUnitPrice(item.getPrice());
        detail.setAmount(scaled(item.getPrice().multiply(BigDecimal.valueOf(row.getQuantity()))));
        return detail;
    }

    private static BigDecimal scaled(BigDecimal amount) {
        return (amount == null ? BigDecimal.ZERO : amount).setScale(2, RoundingMode.HALF_UP);
    }

    private static long cents(BigDecimal amount) {
        return scaled(amount).movePointRight(2).longValueExact();
    }
}
