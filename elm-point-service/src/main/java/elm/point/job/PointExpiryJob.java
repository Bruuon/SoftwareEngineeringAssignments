package elm.point.job;

import elm.point.mapper.PointLedgerMapper;
import elm.point.service.PointLedgerService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class PointExpiryJob {

    private static final int BATCH_SIZE = 100;

    private final PointLedgerMapper mapper;
    private final PointLedgerService ledger;
    private final Clock clock;

    @Scheduled(cron = "${elm.points.expiry.cron:0 0 * * * *}")
    public void expireDuePoints() {
        LocalDateTime cutoff = LocalDateTime.now(clock);
        long afterId = 0;
        List<Long> due;
        do {
            due = mapper.listDueLotIds(cutoff, afterId, BATCH_SIZE);
            for (long lotId : due) {
                try {
                    ledger.expireLot(lotId, cutoff);
                } catch (RuntimeException ex) {
                    log.warn("积分批次作废失败，等待下次扫描 lotId={}", lotId, ex);
                }
                afterId = lotId;
            }
        } while (due.size() == BATCH_SIZE);
    }
}
