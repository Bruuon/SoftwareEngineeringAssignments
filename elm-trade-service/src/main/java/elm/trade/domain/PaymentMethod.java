package elm.trade.domain;

import elm.common.exception.ParamException;

import java.util.Objects;

public final class PaymentMethod {
    public static final int THIRD_PARTY = 1;
    public static final int WALLET = 2;

    private PaymentMethod() {}

    public static boolean usesWallet(Integer method) {
        return Objects.equals(method, WALLET);
    }

    public static boolean supportsRefund(Integer method) {
        return usesWallet(method) || Objects.equals(method, THIRD_PARTY);
    }

    public static void validate(Integer method) {
        if (method != null && method != THIRD_PARTY && method != WALLET) {
            throw new ParamException("未知支付方式");
        }
    }
}
