package elm.api.client;

import elm.api.dto.EscrowOrder;
import elm.api.dto.EscrowPayment;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "elm-wallet-service")
public interface WalletClient {
    @PostMapping("/internal/wallets/escrow-pay")
    void payOrderEscrow(@RequestBody EscrowPayment payment);

    @PostMapping("/internal/wallets/escrow-settle")
    void settleOrderEscrow(@RequestBody EscrowOrder order);

    @PostMapping("/internal/wallets/escrow-refund")
    void refundOrderEscrow(@RequestBody EscrowOrder order);

    @PostMapping("/internal/wallets/after-sale-refund")
    void refundAfterSale(@RequestBody EscrowOrder order);
}
