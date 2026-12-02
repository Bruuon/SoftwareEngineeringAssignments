package elm.wallet.service;

import java.math.BigDecimal;

public interface ThirdPartyPaymentPort {
    String collect(String reference, BigDecimal amount);

    String transfer(String reference, String bankCardNo, BigDecimal amount);
}
