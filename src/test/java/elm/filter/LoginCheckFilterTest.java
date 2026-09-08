package elm.filter;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 登录校验过滤器的单元测试。
 * 401 由过滤器直接返回（早于 DispatcherServlet，走不到 GlobalExceptionHandler），
 * 所以「未登录返回 401」这条只能在这里钉住。
 */
@DisplayName("登录校验过滤器 LoginCheckFilter")
class LoginCheckFilterTest {

    private final LoginCheckFilter filter = new LoginCheckFilter();

    private final FilterChain chain = mock(FilterChain.class);

    @AfterEach
    void tearDown() {
        // 兜底清理，避免某条用例失败后污染同线程的后续用例
        try {
            BaseContext.remove();
        } catch (UnsupportedOperationException ignored) {
            // 实现完成前忽略
        }
    }

    @Test
    @DisplayName("白名单路径直接放行，不校验登录态")
    void doFilter_passesWhiteListedUri() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain, times(1)).doFilter(request, response);
        assertEquals(200, response.getStatus(), "白名单路径不应被过滤器改写状态码");
    }

    @Test
    @DisplayName("注册接口在白名单内，未登录也能访问")
    void doFilter_passesRegisterUri() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/users");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain, times(1)).doFilter(request, response);
        assertEquals(200, response.getStatus(),
                "注册必须免登录，否则新用户既进不来也注册不了");
    }

    @Test
    @DisplayName("白名单按方法区分，同路径的其他方法仍需登录")
    void doFilter_returns401ForOtherMethodOnSameUri() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus(),
                "白名单只放行 POST 注册，同 URI 的查询不能跟着放行");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("未登录访问受保护路径返回 401，且不放行")
    void doFilter_returns401WhenNoSession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus(),
                "未登录必须返回 401，不能沿用 reggie 的 200 + 业务码兜底");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("已登录放行，并把登录身份写入 BaseContext")
    void doFilter_populatesBaseContext() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");
        request.getSession().setAttribute(LoginCheckFilter.SESSION_KEY, new LoginUser(1L, UserRole.CUSTOMER));
        MockHttpServletResponse response = new MockHttpServletResponse();

        // BaseContext 会在过滤器结束时被清理，所以必须在放行的那一刻捕获，不能等 doFilter 返回后再断言
        AtomicReference<LoginUser> captured = new AtomicReference<>();
        doAnswer(invocation -> {
            captured.set(BaseContext.getCurrentUser());
            return null;
        }).when(chain).doFilter(any(), any());

        filter.doFilter(request, response, chain);

        assertNotNull(captured.get(), "放行时 BaseContext 中应已写入登录身份");
        assertEquals(1L, captured.get().getId());
        assertEquals(UserRole.CUSTOMER, captured.get().getRole(),
                "身份类型必须一并写入，M2 的越权校验依赖它区分用户与商家");
    }

    @Test
    @DisplayName("请求结束后清理 ThreadLocal，避免线程复用串号")
    void doFilter_clearsThreadLocal() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");
        request.getSession().setAttribute(LoginCheckFilter.SESSION_KEY, new LoginUser(1L, UserRole.CUSTOMER));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertNull(BaseContext.getCurrentUser(),
                "请求结束后必须清理 BaseContext，否则 Tomcat 复用线程时会读到上一个请求的身份");
    }

    @Test
    @DisplayName("放行过程中抛异常也要清理 ThreadLocal")
    void doFilter_clearsThreadLocalOnException() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");
        request.getSession().setAttribute(LoginCheckFilter.SESSION_KEY, new LoginUser(1L, UserRole.CUSTOMER));
        MockHttpServletResponse response = new MockHttpServletResponse();

        doAnswer(invocation -> {
            throw new RuntimeException("下游炸了");
        }).when(chain).doFilter(any(), any());

        try {
            filter.doFilter(request, response, chain);
        } catch (RuntimeException ignored) {
            // 异常继续往外抛是对的，这里只关心清理有没有做
        }

        assertNull(BaseContext.getCurrentUser(),
                "清理必须写在 finally 里，异常路径同样要清");
    }
}