package elm.wallet.service;

import lombok.RequiredArgsConstructor;
import elm.wallet.entity.WalletAccount;
import elm.wallet.entity.WalletTransaction;
import elm.wallet.mapper.WalletAccountMapper;
import elm.wallet.mapper.WalletTransactionMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

@RequiredArgsConstructor
public class VirtualWalletServiceImpl {
    private final WalletAccountMapper accounts;
    private final WalletTransactionMapper ledger;
    private final WalletRuleServiceImpl rules;
    private final ThirdPartyPaymentPort bank;
    private final Clock clock;

    public WalletAccount account(long owner, String role) {
        throw new UnsupportedOperationException("TODO");
    }

    public WalletTransaction recharge(long owner, String role, BigDecimal amount, String requestNo) {
        throw new UnsupportedOperationException("TODO");
    }

    public WalletTransaction withdraw(long owner, String role, BigDecimal amount, String card, String requestNo) {
        throw new UnsupportedOperationException("TODO");
    }

    public void payOrderEscrow(String orderNo, long buyer, long merchant, BigDecimal amount) {
        throw new UnsupportedOperationException("TODO");
    }

    public void settleOrderEscrow(String orderNo) {
        throw new UnsupportedOperationException("TODO");
    }

    public void refundOrderEscrow(String orderNo) {
        throw new UnsupportedOperationException("TODO");
    }

    public void activateVip(long owner) {
        throw new UnsupportedOperationException("TODO");
    }

    public void adjustLimit(long walletId, BigDecimal limit) {
        throw new UnsupportedOperationException("TODO");
    }

    public void repay(long owner, BigDecimal amount, String requestNo) {
        throw new UnsupportedOperationException("TODO");
    }

    public void accrue(long walletId, LocalDate today) {
        throw new UnsupportedOperationException("TODO");
    }
}
