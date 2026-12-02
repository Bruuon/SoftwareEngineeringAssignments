package elm.wallet.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Map;

class WalletPolicyTest {
    static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }

    static final RechargeRewardPolicy REWARDS =
            new RechargeRewardPolicy(
                    Map.of(
                            money("1000"), money("100"),
                            money("500"), money("40"),
                            money("100"), money("5")));
    static final WithdrawFeePolicy FEES = new WithdrawFeePolicy(money("0.10"), money("0.01"));
    static final OverdraftPolicy CREDIT = new OverdraftPolicy(money("500"), 7, money("0.0005"));

    @ParameterizedTest
    @CsvSource({"99.99,0", "100,5", "499.99,5", "500,40", "999.99,40", "1000,100", "2000,100"})
    void highestQualifyingTierWins(String amount, String reward) {
        assertThat(REWARDS.reward(money(amount))).isEqualByComparingTo(reward);
    }

    @ParameterizedTest
    @CsvSource({"0.01,0.01", "0.15,0.02", "300,30"})
    void withdrawalFeeHonorsMinimumAndRoundsHalfUp(String amount, String fee) {
        assertThat(FEES.fee(money(amount))).isEqualByComparingTo(fee);
    }

    @ParameterizedTest
    @CsvSource({"100,0,0", "100,3,0.15", "10,1,0.01"})
    void interestUsesDebtAndChargeableDays(String debt, long days, String expected) {
        assertThat(CREDIT.interest(money(debt), days)).isEqualByComparingTo(expected);
    }
}
