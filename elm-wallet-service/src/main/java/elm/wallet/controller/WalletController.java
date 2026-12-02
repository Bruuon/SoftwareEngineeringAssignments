package elm.wallet.controller;

import elm.wallet.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class WalletController {
    private final VirtualWalletServiceImpl wallets;
    private final WalletQuery queries;
}
