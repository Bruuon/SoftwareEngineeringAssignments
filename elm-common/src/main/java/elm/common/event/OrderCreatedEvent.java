package elm.common.event;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 订单创建事件。
 *
 * <p>交易服务在 Redis 预扣库存成功后把订单快照投递到消息队列并立即返回， 订单主表与明细由消费者异步写入 MySQL。事件里带全量快照， 消费者不需要再回查购物车或商品服务，购物车在同步链路末尾即可清空。
 */
public class OrderCreatedEvent {

    public static final String TOPIC = "elm-order-created";

    private Long orderId;
    private String orderNo;
    private Long userId;
    private Long shopId;
    private Long addressBookId;
    private Integer status;
    private Integer paymentMethod;

    /** ISO-8601 字符串，避免消息序列化依赖 JavaTimeModule */
    private String paidAt;

    private String createdAt;

    private BigDecimal amount;
    private String couponCode;
    private BigDecimal discountAmount;
    private BigDecimal deliveryFee;
    private Integer pointCount;
    private BigDecimal pointDiscountAmount;
    private BigDecimal payableAmount;
    private String remark;
    private String consignee;
    private String phone;
    private String region;
    private String addressDetail;

    /** Redis 库存预扣凭证，消费者落库成功后据此确认 */
    private String reservationId;

    private List<Line> lines = new ArrayList<>();

    public OrderCreatedEvent() {}

    public Long getOrderId() {
        return orderId;
    }

    public void setOrderId(Long orderId) {
        this.orderId = orderId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getShopId() {
        return shopId;
    }

    public void setShopId(Long shopId) {
        this.shopId = shopId;
    }

    public Long getAddressBookId() {
        return addressBookId;
    }

    public void setAddressBookId(Long addressBookId) {
        this.addressBookId = addressBookId;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(Integer paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public String getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(String paidAt) {
        this.paidAt = paidAt;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCouponCode() {
        return couponCode;
    }

    public void setCouponCode(String couponCode) {
        this.couponCode = couponCode;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public void setDiscountAmount(BigDecimal discountAmount) {
        this.discountAmount = discountAmount;
    }

    public BigDecimal getDeliveryFee() {
        return deliveryFee;
    }

    public void setDeliveryFee(BigDecimal deliveryFee) {
        this.deliveryFee = deliveryFee;
    }

    public Integer getPointCount() {
        return pointCount;
    }

    public void setPointCount(Integer pointCount) {
        this.pointCount = pointCount;
    }

    public BigDecimal getPointDiscountAmount() {
        return pointDiscountAmount;
    }

    public void setPointDiscountAmount(BigDecimal pointDiscountAmount) {
        this.pointDiscountAmount = pointDiscountAmount;
    }

    public BigDecimal getPayableAmount() {
        return payableAmount;
    }

    public void setPayableAmount(BigDecimal payableAmount) {
        this.payableAmount = payableAmount;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public String getConsignee() {
        return consignee;
    }

    public void setConsignee(String consignee) {
        this.consignee = consignee;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public String getAddressDetail() {
        return addressDetail;
    }

    public void setAddressDetail(String addressDetail) {
        this.addressDetail = addressDetail;
    }

    public String getReservationId() {
        return reservationId;
    }

    public void setReservationId(String reservationId) {
        this.reservationId = reservationId;
    }

    public List<Line> getLines() {
        return lines;
    }

    public void setLines(List<Line> lines) {
        this.lines = lines == null ? new ArrayList<>() : lines;
    }

    /** 下单明细快照，字段与 order_details 一一对应。 */
    public static class Line {

        private Long dishId;
        private Long setmealId;
        private Integer itemType;
        private String itemName;
        private String itemImage;
        private String dishFlavor;
        private BigDecimal unitPrice;
        private Integer quantity;
        private BigDecimal amount;

        public Line() {}

        public Long getDishId() {
            return dishId;
        }

        public void setDishId(Long dishId) {
            this.dishId = dishId;
        }

        public Long getSetmealId() {
            return setmealId;
        }

        public void setSetmealId(Long setmealId) {
            this.setmealId = setmealId;
        }

        public Integer getItemType() {
            return itemType;
        }

        public void setItemType(Integer itemType) {
            this.itemType = itemType;
        }

        public String getItemName() {
            return itemName;
        }

        public void setItemName(String itemName) {
            this.itemName = itemName;
        }

        public String getItemImage() {
            return itemImage;
        }

        public void setItemImage(String itemImage) {
            this.itemImage = itemImage;
        }

        public String getDishFlavor() {
            return dishFlavor;
        }

        public void setDishFlavor(String dishFlavor) {
            this.dishFlavor = dishFlavor;
        }

        public BigDecimal getUnitPrice() {
            return unitPrice;
        }

        public void setUnitPrice(BigDecimal unitPrice) {
            this.unitPrice = unitPrice;
        }

        public Integer getQuantity() {
            return quantity;
        }

        public void setQuantity(Integer quantity) {
            this.quantity = quantity;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }
    }
}
