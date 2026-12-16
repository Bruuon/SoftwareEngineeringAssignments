package elm.wallet.service;

import elm.common.exception.*;
import elm.wallet.domain.*;
import elm.wallet.entity.WalletAccount;
import elm.wallet.entity.WalletTransaction;
import elm.wallet.mapper.WalletAccountMapper;
import elm.wallet.mapper.WalletTransactionMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
public class VirtualWalletServiceImpl {
    private static final String PAYMENT = "ORDER_PAY_ESCROW";
    private final WalletAccountMapper accounts;
    private final WalletTransactionMapper ledger;
    private final WalletRuleServiceImpl rules;
    private final ThirdPartyPaymentPort bank;
    private final Clock clock;
    private final WalletTransactionCache transactionCache;

    public WalletAccount account(long owner, String role) {
        // 首次查询不加间隙锁，由唯一索引串行处理同时开户的请求。
        if (accounts.findOwnerId(owner, role) == null) {
            accounts.ensureOwner(owner, role);
        }
        return accounts.lockOwner(owner, role);
    }

    public WalletTransaction recharge(
            long owner, String role, BigDecimal amount, String requestNo) {
        WalletAccount row = account(owner, role);
        String ref = reference(row, requestNo);
        WalletTransaction previous = ledger.find(ref, "RECHARGE");
        if (previous != null) {
            checkAmount(previous, amount);
            return previous;
        }
        VirtualWallet wallet = row.toDomain();
        BigDecimal reward = wallet.recharge(amount, rules.rewards());
        WalletTransaction tx = transaction(ref, "RECHARGE", null, row.getId(), amount);
        tx.setPrincipalDelta(tx.getAmount());
        tx.setBonusDelta(reward);
        tx.setRemark(bank.collect(ref, tx.getAmount()));
        save(row, wallet);
        record(tx);
        return tx;
    }

    public WalletTransaction withdraw(
            long owner, String role, BigDecimal amount, String card, String requestNo) {
        if (card == null || card.isBlank()) {
            throw new ParamException("请填写收款银行卡");
        }
        WalletAccount row = account(owner, role);
        String ref = reference(row, requestNo);
        WalletTransaction previous = ledger.find(ref, "WITHDRAW");
        if (previous != null) {
            checkAmount(previous, amount);
            return previous;
        }
        VirtualWallet wallet = row.toDomain();
        Withdrawal result = wallet.withdraw(amount, rules.fees());
        WalletTransaction tx = transaction(ref, "WITHDRAW", row.getId(), null, amount);
        tx.setFeeAmount(result.fee());
        tx.setPrincipalDelta(tx.getAmount());
        tx.setBonusDelta(result.bonusRecovered());
        tx.setRemark(bank.transfer(ref, card, result.netAmount()));
        save(row, wallet);
        record(tx);
        return tx;
    }

    public void payOrderEscrow(String orderNo, long buyer, long merchant, BigDecimal amount) {
        if (orderNo == null
                || orderNo.isBlank()
                || amount == null
                || amount.signum() < 0
                || buyer <= 0
                || merchant <= 0) {
            throw new ParamException("订单付款参数无效");
        }
        WalletAccount from = account(buyer, "CUSTOMER");
        WalletAccount to = account(merchant, "MERCHANT");
        WalletTransaction previous = ledger.find(orderNo, PAYMENT);
        if (previous != null) {
            checkAmount(previous, amount);
            if (!Objects.equals(previous.getFromWalletId(), from.getId())
                    || !Objects.equals(previous.getToWalletId(), to.getId())) {
                throw new BusinessException("订单付款方或收款方不匹配");
            }
            return;
        }
        WalletTransaction tx = transaction(orderNo, PAYMENT, from.getId(), to.getId(), amount);
        tx.setStatus("FROZEN");
        // 红包足额抵扣时仍留下订单状态记录，实际资金变动为零。
        if (tx.getAmount().signum() > 0) {
            VirtualWallet source = from.toDomain();
            VirtualWallet destination = to.toDomain();
            applyInterest(from, source, LocalDate.now(clock));
            DebitAllocation allocation = source.debitForOrder(amount, LocalDateTime.now(clock));
            destination.creditFrozen(amount);
            tx.setBonusDelta(allocation.bonusUsed());
            tx.setPrincipalDelta(allocation.principalUsed());
            tx.setOverdraftDelta(allocation.overdraftUsed());
            save(from, source);
            save(to, destination);
        }
        record(tx);
    }

    public void settleOrderEscrow(String orderNo) {
        WalletTransaction pay = requirePayment(orderNo);
        if ("SUCCESS".equals(pay.getStatus())) {
            return;
        }
        if (!"FROZEN".equals(pay.getStatus())) {
            throw new BusinessException("该笔订单已结算或退回");
        }
        WalletAccount seller = accounts.lockId(pay.getToWalletId());
        VirtualWallet wallet = seller.toDomain();
        if (pay.getAmount().signum() > 0) {
            wallet.unfreezeToPrincipal(pay.getAmount());
            save(seller, wallet);
        }
        finish(
                pay,
                "SUCCESS",
                transaction(
                        orderNo,
                        "ORDER_SETTLE_UNFREEZE",
                        seller.getId(),
                        seller.getId(),
                        pay.getAmount()));
    }

    public void refundOrderEscrow(String orderNo) {
        refundOrder(orderNo, false);
    }

    public void refundAfterSale(String orderNo) {
        refundOrder(orderNo, true);
    }

    private void refundOrder(String orderNo, boolean allowSettled) {
        WalletTransaction pay = requirePayment(orderNo);
        if ("REFUNDED".equals(pay.getStatus())) {
            return;
        }
        boolean frozen = "FROZEN".equals(pay.getStatus());
        if (!frozen && !(allowSettled && "SUCCESS".equals(pay.getStatus()))) {
            throw new BusinessException("该笔订单已结算或退回");
        }
        WalletAccount buyer = accounts.lockId(pay.getFromWalletId());
        WalletAccount seller = accounts.lockId(pay.getToWalletId());
        VirtualWallet source = seller.toDomain();
        VirtualWallet destination = buyer.toDomain();
        applyInterest(buyer, destination, LocalDate.now(clock));
        if (pay.getAmount().signum() > 0) {
            if (frozen) {
                source.deductFrozenForRefund(pay.getAmount());
            } else {
                source.reverseSettledSale(pay.getAmount());
            }
        }
        destination.refundToBuyer(
                new DebitAllocation(
                        pay.getBonusDelta(), pay.getPrincipalDelta(), pay.getOverdraftDelta()));
        save(seller, source);
        save(buyer, destination);
        WalletTransaction refund =
                transaction(
                        orderNo, "ORDER_REFUND", seller.getId(), buyer.getId(), pay.getAmount());
        refund.setBonusDelta(pay.getBonusDelta());
        refund.setPrincipalDelta(pay.getPrincipalDelta());
        refund.setOverdraftDelta(pay.getOverdraftDelta());
        finish(pay, "REFUNDED", refund);
    }

    private WalletTransaction requirePayment(String orderNo) {
        WalletTransaction pay = ledger.find(orderNo, PAYMENT);
        if (pay == null) {
            throw new NotFoundException("订单付款流水不存在");
        }
        return pay;
    }

    private void finish(WalletTransaction original, String status, WalletTransaction movement) {
        original.setStatus(status);
        ledger.updateById(original);
        ledger.insert(movement);
        transactionCache.ledgerChanged(original.getFromWalletId(), original.getToWalletId());
    }

    private void record(WalletTransaction transaction) {
        ledger.insert(transaction);
        transactionCache.ledgerChanged(transaction.getFromWalletId(), transaction.getToWalletId());
    }

    public void activateVip(long owner) {
        WalletAccount row = account(owner, "CUSTOMER");
        if (!row.isVipFlag()) {
            VirtualWallet wallet = row.toDomain();
            wallet.activateVip(rules.credit().defaultLimit());
            row.setVipFlag(true);
            save(row, wallet);
            // 会员标记和透支额度也参与余额展示，没有流水时同样要换版本号失效余额缓存。
            transactionCache.ledgerChanged(row.getId(), null);
        }
    }

    public void adjustLimit(long walletId, BigDecimal limit) {
        WalletAccount row = requireWallet(walletId);
        if (!"CUSTOMER".equals(row.getOwnerType())) {
            throw new BusinessException("仅顾客可开通透支");
        }
        VirtualWallet wallet = row.toDomain();
        wallet.adjustOverdraftLimit(limit);
        row.setVipFlag(true);
        save(row, wallet);
        transactionCache.ledgerChanged(row.getId(), null);
    }

    public void repay(long owner, BigDecimal amount, String requestNo) {
        WalletAccount row = account(owner, "CUSTOMER");
        String ref = reference(row, requestNo);
        WalletTransaction previous = ledger.find(ref, "OVERDRAFT_REPAY");
        if (previous != null) {
            checkAmount(previous, amount);
            return;
        }
        VirtualWallet wallet = row.toDomain();
        applyInterest(row, wallet, LocalDate.now(clock));
        BigDecimal oldInterest = wallet.accruedInterest();
        BigDecimal oldDebt = wallet.usedOverdraft();
        wallet.repayOverdraft(amount);
        WalletTransaction tx = transaction(ref, "OVERDRAFT_REPAY", null, row.getId(), amount);
        tx.setFeeAmount(oldInterest.subtract(wallet.accruedInterest()));
        tx.setOverdraftDelta(oldDebt.subtract(wallet.usedOverdraft()));
        tx.setRemark(bank.collect(ref, tx.getAmount()));
        save(row, wallet);
        record(tx);
    }

    public void accrue(long walletId, LocalDate today) {
        WalletAccount row = requireWallet(walletId);
        VirtualWallet wallet = row.toDomain();
        applyInterest(row, wallet, today);
        save(row, wallet);
    }

    private void applyInterest(WalletAccount row, VirtualWallet wallet, LocalDate today) {
        if (wallet.usedOverdraft().signum() == 0) {
            return;
        }
        BigDecimal charge = wallet.accrueInterestIfOverdue(today, rules.credit());
        if (charge.signum() > 0) {
            WalletTransaction tx =
                    transaction(
                            row.getId() + "-" + today,
                            "OVERDRAFT_INTEREST",
                            row.getId(),
                            null,
                            charge);
            tx.setFeeAmount(charge);
            record(tx);
        }
    }

    private WalletAccount requireWallet(long id) {
        WalletAccount row = accounts.lockId(id);
        if (row == null) {
            throw new NotFoundException("钱包不存在");
        }
        return row;
    }

    private void save(WalletAccount row, VirtualWallet wallet) {
        row.apply(wallet);
        accounts.updateById(row);
    }

    private static String reference(WalletAccount row, String requestNo) {
        String key =
                requestNo == null || requestNo.isBlank() ? UUID.randomUUID().toString() : requestNo;
        if (key.length() > 40) {
            throw new ParamException("请求编号过长");
        }
        return row.getId() + "-" + key;
    }

    private static void checkAmount(WalletTransaction previous, BigDecimal amount) {
        if (amount == null
                || previous.getAmount().compareTo(amount.setScale(2, RoundingMode.HALF_UP)) != 0) {
            throw new BusinessException("重复的业务单号对应不同金额");
        }
    }

    private WalletTransaction transaction(
            String ref, String type, Long from, Long to, BigDecimal amount) {
        WalletTransaction tx = new WalletTransaction();
        tx.setTxNo(UUID.randomUUID().toString());
        tx.setBizNo(ref);
        tx.setTxType(type);
        tx.setFromWalletId(from);
        tx.setToWalletId(to);
        tx.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        tx.setStatus("SUCCESS");
        tx.setCreatedAt(LocalDateTime.now(clock));
        tx.setFeeAmount(BigDecimal.ZERO);
        tx.setBonusDelta(BigDecimal.ZERO);
        tx.setPrincipalDelta(BigDecimal.ZERO);
        tx.setOverdraftDelta(BigDecimal.ZERO);
        return tx;
    }
}
