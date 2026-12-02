package elm.coupon.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import elm.api.dto.OrderSnapshotDTO;
import elm.coupon.entity.*;
import elm.coupon.model.*;
import elm.coupon.service.CouponUsageService;

import org.junit.jupiter.api.Test;

import java.util.List;

class InternalCouponControllerTest {

    @Test
    void mapsBothThresholdCasesAndDelegatesUsageAndRelease() {
        var usage = mock(CouponUsageService.class);
        var controller = new InternalCouponController(usage);
        var order = new OrderSnapshotDTO(1L, 3000L, List.of(new OrderSnapshotDTO.Line(1L, 3000L)));
        Coupon coupon = new Coupon();
        coupon.setCode("demo");
        coupon.setFaceValue(500L);
        CouponTemplate template = new CouponTemplate();
        CouponOption option = new CouponOption(coupon, template, Evaluation.usable(500L));
        when(usage.listOptions(any())).thenReturn(List.of(option));
        when(usage.evaluate(eq("demo"), any())).thenReturn(option);
        assertThat(controller.listOptions(order).get(0).getThreshold()).isEqualByComparingTo("0");
        template.setThreshold(2000L);
        assertThat(controller.listOptions(order).get(0).getThreshold()).isEqualByComparingTo("20");
        assertThat(controller.evaluate("demo", order).getDiscount()).isEqualTo(500L);
        when(usage.use(eq("demo"), any(), eq(3L))).thenReturn(500L);
        assertThat(controller.use("demo", order, 3L)).isEqualTo(500L);
        controller.release("demo", 3L);
        verify(usage).release("demo", 3L);
    }
}
