package elm.wallet.service;

import lombok.RequiredArgsConstructor;
import elm.wallet.domain.OverdraftPolicy;
import elm.wallet.domain.RechargeRewardPolicy;
import elm.wallet.domain.WithdrawFeePolicy;
import elm.wallet.entity.WalletRule;
import elm.wallet.mapper.WalletRuleMapper;
import java.util.List;

@RequiredArgsConstructor
public class WalletRuleServiceImpl {
    private final WalletRuleMapper mapper;

    public List<WalletRule> list() {
        throw new UnsupportedOperationException("TODO");
    }

    public WalletRule save(Long id, WalletRule rule) {
        throw new UnsupportedOperationException("TODO");
    }

    public void status(long id, boolean enabled) {
        throw new UnsupportedOperationException("TODO");
    }

    public void remove(long id) {
        throw new UnsupportedOperationException("TODO");
    }

    public RechargeRewardPolicy rewards() {
        throw new UnsupportedOperationException("TODO");
    }

    public WithdrawFeePolicy fees() {
        throw new UnsupportedOperationException("TODO");
    }

    public OverdraftPolicy credit() {
        throw new UnsupportedOperationException("TODO");
    }
}
