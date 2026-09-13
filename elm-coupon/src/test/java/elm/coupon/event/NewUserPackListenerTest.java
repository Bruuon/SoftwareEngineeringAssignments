package elm.coupon.event;

import elm.common.event.UserRegisteredEvent;
import elm.common.exception.BusinessException;
import elm.coupon.service.CouponGrantService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 新人红包（S1）。注册事件 → 配置的几个模板各发一张。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("新人红包监听 NewUserPackListener")
class NewUserPackListenerTest {

    @Mock
    private CouponGrantService grantService;

    @InjectMocks
    private NewUserPackListener listener;

    @Test
    @DisplayName("配置了三个模板就发三张，来源标记为 REGISTER")
    void onUserRegistered_grantsEachConfiguredTemplate() {
        listener.setTemplateIds(Arrays.asList(11L, 12L, 13L));

        listener.onUserRegistered(new UserRegisteredEvent(7L));

        verify(grantService).grantTo(eq(7L), eq(11L), anyString(), eq("REGISTER"));
        verify(grantService).grantTo(eq(7L), eq(12L), anyString(), eq("REGISTER"));
        verify(grantService).grantTo(eq(7L), eq(13L), anyString(), eq("REGISTER"));
    }

    @Test
    @DisplayName("幂等键由用户与模板确定，事件重复投递不会多发")
    void onUserRegistered_usesDeterministicRequestId() {
        listener.setTemplateIds(Collections.singletonList(11L));

        listener.onUserRegistered(new UserRegisteredEvent(7L));

        verify(grantService).grantTo(eq(7L), eq(11L), eq("REGISTER:7:11"), eq("REGISTER"));
    }

    @Test
    @DisplayName("某一张发放失败不影响其余几张，也不让注册失败")
    void onUserRegistered_continuesWhenOneFails() {
        listener.setTemplateIds(Arrays.asList(11L, 12L, 13L));
        doThrow(new BusinessException("已抢完"))
                .when(grantService).grantTo(anyLong(), eq(12L), anyString(), anyString());

        assertDoesNotThrow(() -> listener.onUserRegistered(new UserRegisteredEvent(7L)));

        verify(grantService).grantTo(eq(7L), eq(11L), anyString(), anyString());
        verify(grantService).grantTo(eq(7L), eq(13L), anyString(), anyString());
    }

    @Test
    @DisplayName("未配置模板时什么都不做")
    void onUserRegistered_doesNothingWhenNotConfigured() {
        listener.setTemplateIds(Collections.emptyList());

        listener.onUserRegistered(new UserRegisteredEvent(7L));

        verify(grantService, never()).grantTo(anyLong(), anyLong(), any(), any());
    }
}
