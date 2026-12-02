package elm.api.dto;

import java.math.BigDecimal;

public record EscrowPayment(String orderNo, long buyerId, long merchantId, BigDecimal amount) {
}
