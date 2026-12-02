package elm.wallet.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** 课程演示通道。相同业务号对应同一个模拟回执，不访问真实银行卡。 */
@Component
public class MockBankChannelAdapter implements ThirdPartyPaymentPort {
    @Override
    public String collect(String reference, BigDecimal amount) {
        return "DEMO-IN-" + reference;
    }

    @Override
    public String transfer(String reference, String bankCardNo, BigDecimal amount) {
        return "DEMO-OUT-" + reference;
    }
}
