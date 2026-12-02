package elm.wallet.service;

import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.wallet.domain.*;
import elm.wallet.entity.WalletRule;
import elm.wallet.mapper.WalletRuleMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

@Service
@RequiredArgsConstructor
public class WalletRuleServiceImpl {
    private final WalletRuleMapper mapper;

    public List<WalletRule> list() {
        return mapper.selectList(null);
    }

    public WalletRule save(Long id, WalletRule rule) {
        if (rule == null || rule.getKind() == null) {
            throw new ParamException("请指定规则类型");
        }
        switch (rule.getKind()) {
            case "RECHARGE_REWARD" -> {
                nonNegative(rule.getThresholdAmount());
                nonNegative(rule.getRewardAmount());
            }
            case "WITHDRAW_FEE" -> {
                rate(rule.getFeeRate());
                nonNegative(rule.getMinimumFee());
            }
            case "OVERDRAFT_POLICY" -> {
                rate(rule.getDailyRate());
                nonNegative(rule.getDefaultLimit());
                if (rule.getGraceDays() == null || rule.getGraceDays() < 0) {
                    throw new ParamException("免息天数不能为负");
                }
            }
            default -> throw new ParamException("未知规则类型");
        }
        rule.setId(id);
        if (rule.getEnabled() == null) {
            rule.setEnabled(true);
        }
        if (id == null) {
            mapper.insert(rule);
        } else {
            require(id);
            mapper.updateById(rule);
        }
        return rule;
    }

    private static void nonNegative(BigDecimal value) {
        if (value == null || value.signum() < 0) {
            throw new ParamException("规则金额或比率不能缺失或为负");
        }
    }

    private static void rate(BigDecimal value) {
        nonNegative(value);
        if (value.compareTo(BigDecimal.ONE) > 0) {
            throw new ParamException("比率不能超过 1");
        }
    }

    private WalletRule require(long id) {
        WalletRule rule = mapper.selectById(id);
        if (rule == null) {
            throw new NotFoundException("钱包规则不存在");
        }
        return rule;
    }

    public void status(long id, boolean enabled) {
        WalletRule rule = require(id);
        rule.setEnabled(enabled);
        mapper.updateById(rule);
    }

    public void remove(long id) {
        require(id);
        mapper.deleteById(id);
    }

    private List<WalletRule> active(String kind) {
        return list().stream()
                .filter(rule -> Boolean.TRUE.equals(rule.getEnabled()))
                .filter(rule -> kind.equals(rule.getKind()))
                .sorted(Comparator.comparing(WalletRule::getId).reversed())
                .toList();
    }

    public RechargeRewardPolicy rewards() {
        Map<BigDecimal, BigDecimal> tiers = new TreeMap<>();
        for (WalletRule rule : active("RECHARGE_REWARD")) {
            tiers.putIfAbsent(rule.getThresholdAmount(), rule.getRewardAmount());
        }
        return new RechargeRewardPolicy(tiers);
    }

    public WithdrawFeePolicy fees() {
        return active("WITHDRAW_FEE").stream()
                .findFirst()
                .map(rule -> new WithdrawFeePolicy(rule.getFeeRate(), rule.getMinimumFee()))
                .orElse(new WithdrawFeePolicy(BigDecimal.ZERO, BigDecimal.ZERO));
    }

    public OverdraftPolicy credit() {
        return active("OVERDRAFT_POLICY").stream()
                .findFirst()
                .map(
                        rule ->
                                new OverdraftPolicy(
                                        rule.getDefaultLimit(),
                                        rule.getGraceDays(),
                                        rule.getDailyRate()))
                .orElse(new OverdraftPolicy(BigDecimal.ZERO, 0, BigDecimal.ZERO));
    }
}
