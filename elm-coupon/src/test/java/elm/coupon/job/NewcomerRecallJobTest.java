package elm.coupon.job;

import elm.coupon.service.CouponRecallService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 定时入口只负责按点调用 Service，这条测试钉住"调了且只调一次" */
@ExtendWith(MockitoExtension.class)
@DisplayName("过期召回定时任务 NewcomerRecallJob")
class NewcomerRecallJobTest {

    @Mock
    private CouponRecallService recallService;

    @InjectMocks
    private NewcomerRecallJob job;

    @Test
    @DisplayName("触发一次即调用一次召回")
    void run_invokesRecallOnce() {
        when(recallService.recallExpiredNewcomers()).thenReturn(2);

        job.run();

        verify(recallService).recallExpiredNewcomers();
    }
}
