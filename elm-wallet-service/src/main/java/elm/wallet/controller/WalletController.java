package elm.wallet.controller;

import elm.common.*;
import elm.common.exception.ForbiddenException;
import elm.wallet.dto.FundsReceipt;
import elm.wallet.service.VirtualWalletServiceImpl;
import elm.wallet.service.WalletQuery;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/wallets/me")
@RequiredArgsConstructor
public class WalletController {
    private final VirtualWalletServiceImpl wallets;
    private final WalletQuery queries;

    public record Funds(BigDecimal amount, String requestNo, String bankCardNo) {}

    private LoginUser owner() {
        LoginUser user = UserContext.getCurrentUser();
        if (user.getRole() == UserRole.ADMIN) {
            throw new ForbiddenException("请使用顾客或商家账号");
        }
        return user;
    }

    @GetMapping
    public Result<WalletQuery.Details> detail() {
        LoginUser user = owner();
        return Result.success(queries.detail(user.getId(), user.getRole().name()));
    }

    @PostMapping("/recharges")
    public Result<FundsReceipt> recharge(@RequestBody Funds funds) {
        LoginUser user = owner();
        return Result.success(
                FundsReceipt.from(
                        wallets.recharge(
                                user.getId(),
                                user.getRole().name(),
                                funds.amount(),
                                funds.requestNo())));
    }

    @PostMapping("/withdrawals")
    public Result<FundsReceipt> withdraw(@RequestBody Funds funds) {
        LoginUser user = owner();
        return Result.success(
                FundsReceipt.from(
                        wallets.withdraw(
                                user.getId(),
                                user.getRole().name(),
                                funds.amount(),
                                funds.bankCardNo(),
                                funds.requestNo())));
    }

    @PostMapping("/vip")
    public Result<Void> vip() {
        wallets.activateVip(UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可开通 VIP"));
        return Result.success(null);
    }

    @PostMapping("/repayments")
    public Result<Void> repay(@RequestBody Funds funds) {
        wallets.repay(
                UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可还款"),
                funds.amount(),
                funds.requestNo());
        return Result.success(null);
    }

    @GetMapping("/transactions")
    public Result<PageResult<WalletQuery.Entry>> transactions(
            PageQuery page, @RequestParam(required = false) String txType) {
        LoginUser user = owner();
        return Result.success(
                queries.transactions(user.getId(), user.getRole().name(), page, txType));
    }
}
