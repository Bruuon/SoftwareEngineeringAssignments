package elm.wallet.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.wallet.entity.WalletRule;
import elm.wallet.mapper.WalletRuleMapper;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

class WalletRuleServiceImplTest {
    private final WalletRuleMapper mapper = mock(WalletRuleMapper.class);
    private final WalletRuleServiceImpl service = new WalletRuleServiceImpl(mapper);

    @Test
    void disabledRewardDoesNotApply() {
        WalletRule rule = reward();
        rule.setEnabled(false);
        when(mapper.selectList(any())).thenReturn(List.of(rule));
        assertThat(service.rewards().reward(new BigDecimal("100"))).isEqualByComparingTo("0");
    }

    @Test
    void savesReadsEditsDisablesAndRemovesRule() {
        WalletRule rule = reward();
        service.save(null, rule);
        verify(mapper).insert(rule);
        rule.setId(1L);
        when(mapper.selectById(1L)).thenReturn(rule);
        when(mapper.selectList(any())).thenReturn(List.of(rule));
        assertThat(service.list()).containsExactly(rule);
        rule.setRewardAmount(new BigDecimal("7"));
        service.save(1L, rule);
        assertThat(service.rewards().reward(new BigDecimal("100"))).isEqualByComparingTo("7");
        service.status(1L, false);
        assertThat(rule.getEnabled()).isFalse();
        service.remove(1L);
        verify(mapper).deleteById(1L);
    }

    @Test
    void rejectsNegativeRewardAndUnknownRuleId() {
        WalletRule invalid = reward();
        invalid.setRewardAmount(BigDecimal.ONE.negate());
        assertThatThrownBy(() -> service.save(null, invalid)).isInstanceOf(ParamException.class);
        assertThatThrownBy(() -> service.status(999L, true)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void configuresFeesAndOverdraftWithNewestEnabledRule() {
        WalletRule fee = new WalletRule();
        fee.setKind("WITHDRAW_FEE");
        fee.setFeeRate(new BigDecimal("0.08"));
        fee.setMinimumFee(new BigDecimal("0.05"));
        service.save(null, fee);
        fee.setId(3L);
        WalletRule credit = new WalletRule();
        credit.setKind("OVERDRAFT_POLICY");
        credit.setDailyRate(new BigDecimal("0.001"));
        credit.setDefaultLimit(new BigDecimal("300"));
        credit.setGraceDays(5);
        service.save(null, credit);
        credit.setId(4L);
        when(mapper.selectList(any())).thenReturn(List.of(fee, credit));
        assertThat(service.fees().fee(new BigDecimal("100"))).isEqualByComparingTo("8");
        assertThat(service.credit().graceDays()).isEqualTo(5);
        assertThat(service.credit().defaultLimit()).isEqualByComparingTo("300");
        credit.setGraceDays(-1);
        assertThatThrownBy(() -> service.save(4L, credit)).isInstanceOf(ParamException.class);
        fee.setFeeRate(new BigDecimal("1.01"));
        assertThatThrownBy(() -> service.save(3L, fee)).isInstanceOf(ParamException.class);
    }

    @Test
    void unknownOrAbsentRuleTypeIsRejected() {
        assertThatThrownBy(() -> service.save(null, null)).isInstanceOf(ParamException.class);
        WalletRule invalid = new WalletRule();
        assertThatThrownBy(() -> service.save(null, invalid)).isInstanceOf(ParamException.class);
        invalid.setKind("UNKNOWN");
        assertThatThrownBy(() -> service.save(null, invalid)).isInstanceOf(ParamException.class);
    }

    private WalletRule reward() {
        WalletRule rule = new WalletRule();
        rule.setKind("RECHARGE_REWARD");
        rule.setThresholdAmount(new BigDecimal("100"));
        rule.setRewardAmount(new BigDecimal("5"));
        rule.setEnabled(true);
        return rule;
    }
}
