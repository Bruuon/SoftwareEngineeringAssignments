package elm.trade.domain;

public enum RefundStatus {
    MERCHANT_PENDING,
    MERCHANT_REJECTED,
    PLATFORM_PENDING,
    PLATFORM_REJECTED,
    REFUNDED,
    WITHDRAWN;

    public boolean reviewing() {
        return this == MERCHANT_PENDING || this == PLATFORM_PENDING;
    }
}
