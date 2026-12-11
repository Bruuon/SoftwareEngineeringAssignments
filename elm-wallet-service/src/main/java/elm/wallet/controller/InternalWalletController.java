package elm.wallet.controller;

import elm.api.client.WalletClient;
import elm.api.dto.EscrowOrder;
import elm.api.dto.EscrowPayment;
import elm.wallet.service.VirtualWalletServiceImpl;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InternalWalletController implements WalletClient {
    private final VirtualWalletServiceImpl wallets;

    @Override
    public void payOrderEscrow(EscrowPayment payment) {
        wallets.payOrderEscrow(
                payment.orderNo(), payment.buyerId(), payment.merchantId(), payment.amount());
    }

    @Override
    public void settleOrderEscrow(EscrowOrder order) {
        wallets.settleOrderEscrow(order.orderNo());
    }

    @Override
    public void refundOrderEscrow(EscrowOrder order) {
        wallets.refundOrderEscrow(order.orderNo());
    }

    @Override
    public void refundAfterSale(EscrowOrder order) {
        wallets.refundAfterSale(order.orderNo());
    }
}
