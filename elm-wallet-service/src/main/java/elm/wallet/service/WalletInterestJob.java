package elm.wallet.service;

import elm.wallet.mapper.WalletAccountMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

@Component
@RequiredArgsConstructor
public class WalletInterestJob {
    private final WalletAccountMapper accounts;
    private final VirtualWalletServiceImpl wallets;
    private final Clock clock;

    @Scheduled(cron = "0 5 0 * * *")
    public void daily() {
        accrue(LocalDate.now(clock));
    }

    public void accrue(LocalDate date) {
        for (Long id : accounts.borrowers()) {
            wallets.accrue(id, date);
        }
    }
}
