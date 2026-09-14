package elm.coupon.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 订单快照——优惠计算的唯一入参。
 *
 * 这是一个值对象，不是 Order 实体：红包模块只需要"金额多少、每行属于哪个分类"，
 * 不依赖交易模块的任何类型；将来优惠要分摊到每个商品行（CR-3）也有地方放。
 * 金额单位为分。
 */
public class OrderSnapshot {

    private Long shopId;

    /** 商品总额（分）。现有四种红包的计算基数，不含配送费 */
    private long itemsTotal;

    /** 配送费（分）。现有规则不碰它，留给免配送费券（CR-2）作用 */
    private long deliveryFee;

    private List<Line> lines = new ArrayList<>();

    public OrderSnapshot() {
    }

    public OrderSnapshot(Long shopId, long itemsTotal, List<Line> lines) {
        this.shopId = shopId;
        this.itemsTotal = itemsTotal;
        this.lines = lines == null ? new ArrayList<>() : lines;
    }

    public Long getShopId() {
        return shopId;
    }

    public void setShopId(Long shopId) {
        this.shopId = shopId;
    }

    public long getDeliveryFee() {
        return deliveryFee;
    }

    public void setDeliveryFee(long deliveryFee) {
        this.deliveryFee = deliveryFee;
    }

    public long getItemsTotal() {
        return itemsTotal;
    }

    public void setItemsTotal(long itemsTotal) {
        this.itemsTotal = itemsTotal;
    }

    public List<Line> getLines() {
        return lines;
    }

    public void setLines(List<Line> lines) {
        this.lines = lines;
    }

    /** 一个商品行：分类 + 该行金额（分） */
    public static class Line {

        private Long categoryId;

        private long amount;

        public Line() {
        }

        public Line(Long categoryId, long amount) {
            this.categoryId = categoryId;
            this.amount = amount;
        }

        public Long getCategoryId() {
            return categoryId;
        }

        public void setCategoryId(Long categoryId) {
            this.categoryId = categoryId;
        }

        public long getAmount() {
            return amount;
        }

        public void setAmount(long amount) {
            this.amount = amount;
        }
    }
}
