package elm.wallet.controller;

import elm.common.*;
import elm.wallet.dto.WalletRuleData;
import elm.wallet.service.*;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminWalletController {
    private final VirtualWalletServiceImpl wallets;
    private final WalletRuleServiceImpl rules;
    private final WalletQuery queries;
    private final WalletInterestJob job;

    public record Limit(BigDecimal limit) {}

    public record Status(boolean enabled) {}

    private void admin() {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作");
    }

    @GetMapping("/wallet-rules")
    public Result<List<WalletRuleData>> rules() {
        admin();
        return Result.success(rules.list().stream().map(WalletRuleData::from).toList());
    }

    @PostMapping("/wallet-rules")
    public Result<WalletRuleData> create(@RequestBody WalletRuleData rule) {
        admin();
        return Result.success(WalletRuleData.from(rules.save(null, rule.toRule())));
    }

    @PutMapping("/wallet-rules/{id}")
    public Result<WalletRuleData> edit(@PathVariable long id, @RequestBody WalletRuleData rule) {
        admin();
        return Result.success(WalletRuleData.from(rules.save(id, rule.toRule())));
    }

    @PatchMapping("/wallet-rules/{id}/status")
    public Result<Void> status(@PathVariable long id, @RequestBody Status status) {
        admin();
        rules.status(id, status.enabled());
        return Result.success(null);
    }

    @DeleteMapping("/wallet-rules/{id}")
    public Result<Void> remove(@PathVariable long id) {
        admin();
        rules.remove(id);
        return Result.success(null);
    }

    @GetMapping("/wallets")
    public Result<PageResult<WalletQuery.Balance>> accounts(PageQuery page) {
        admin();
        return Result.success(queries.accounts(page));
    }

    @PatchMapping("/wallets/{id}/overdraft-limit")
    public Result<Void> limit(@PathVariable long id, @RequestBody Limit limit) {
        admin();
        wallets.adjustLimit(id, limit.limit());
        return Result.success(null);
    }

    @PostMapping("/wallets/accrue-interest")
    public Result<Void> accrue() {
        admin();
        job.daily();
        return Result.success(null);
    }
}
