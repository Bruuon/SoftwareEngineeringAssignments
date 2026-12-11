package elm.trade.service.impl;

import lombok.RequiredArgsConstructor;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RefundEscalationJob {
    private final RefundService refunds;

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void escalateExpired() {
        refunds.escalateExpired();
    }
}
