package elm.coupon.job;

import elm.coupon.service.CouponRecallService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每天凌晨扫一遍。逻辑全在 Service，这里只负责按点调用 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NewcomerRecallJob {

    private final CouponRecallService recallService;

    @Scheduled(cron = "${elm.coupon.recall.cron:0 0 3 * * ?}")
    public void run() {
        int recalled = recallService.recallExpiredNewcomers();
        log.info("新人红包过期召回完成，本次召回 {} 人", recalled);
    }
}
