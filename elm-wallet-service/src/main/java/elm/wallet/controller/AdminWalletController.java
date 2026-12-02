package elm.wallet.controller;

import elm.wallet.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AdminWalletController {
    private final VirtualWalletServiceImpl wallets;
    private final WalletRuleServiceImpl rules;
    private final WalletQuery queries;
    private final WalletInterestJob job;
}
