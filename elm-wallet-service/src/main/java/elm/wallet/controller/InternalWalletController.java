package elm.wallet.controller;

import elm.wallet.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InternalWalletController {
    private final VirtualWalletServiceImpl wallets;
}
