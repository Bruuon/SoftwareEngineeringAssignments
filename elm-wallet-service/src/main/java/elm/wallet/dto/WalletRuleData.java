package elm.wallet.dto;

import elm.wallet.entity.WalletRule;

import java.math.BigDecimal;

public record WalletRuleData(
        Long id,
        String kind,
        BigDecimal thresholdAmount,
        BigDecimal rewardAmount,
        BigDecimal feeRate,
        BigDecimal minimumFee,
        BigDecimal defaultLimit,
        Integer graceDays,
        BigDecimal dailyRate,
        Boolean enabled) {
    public static WalletRuleData from(WalletRule rule) {
        return new WalletRuleData(
                rule.getId(),
                rule.getKind(),
                rule.getThresholdAmount(),
                rule.getRewardAmount(),
                rule.getFeeRate(),
                rule.getMinimumFee(),
                rule.getDefaultLimit(),
                rule.getGraceDays(),
                rule.getDailyRate(),
                rule.getEnabled());
    }

    public WalletRule toRule() {
        WalletRule rule = new WalletRule();
        rule.setId(id);
        rule.setKind(kind);
        rule.setThresholdAmount(thresholdAmount);
        rule.setRewardAmount(rewardAmount);
        rule.setFeeRate(feeRate);
        rule.setMinimumFee(minimumFee);
        rule.setDefaultLimit(defaultLimit);
        rule.setGraceDays(graceDays);
        rule.setDailyRate(dailyRate);
        rule.setEnabled(enabled);
        return rule;
    }
}
