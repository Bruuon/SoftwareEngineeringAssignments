package elm.coupon.job;

import elm.coupon.service.CouponRecallService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每天凌晨扫一遍。逻辑全在 Service，这里只负责按点调用 */
@Component
public class NewcomerRecallJob {

    private static final Logger log = LoggerFactory.getLogger(NewcomerRecallJob.class);

    @Autowired
    private CouponRecallService recallService;

    @Scheduled(cron = "${elm.coupon.recall.cron:0 0 3 * * ?}")
    public void run() {
        int recalled = recallService.recallExpiredNewcomers();
        log.info("新人红包过期召回完成，本次召回 {} 人", recalled);
    }
}
