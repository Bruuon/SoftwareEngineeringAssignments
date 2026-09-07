package elm.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

/**
 * 登录校验过滤器。
 *
 * 白名单内的路径直接放行；其余路径要求 Session 中存在登录身份，
 * 否则直接返回 401（不进入 DispatcherServlet，所以不走 GlobalExceptionHandler）。
 *
 * 放行前把登录身份写入 BaseContext，请求结束后必须清理，否则 Tomcat 线程复用会串号。
 */
public class LoginCheckFilter implements Filter {

    /** Session 中保存登录身份的 key，全组统一使用此常量，不要写字面量 */
    public static final String SESSION_KEY = "loginUser";

    /**
     * 无需登录即可访问的接口，格式为 "METHOD /path"。
     *
     * 必须带上方法：注册是 POST /api/v1/users，而 GET /api/v1/users 是需要鉴权的查询，
     * 只比对 URI 会把两者一起放行。
     *
     * 顾客与商家分设两套登录入口：作业要求把用户模块与商家模块列为独立模块，
     * 且二者凭证结构不同，合并成单一端点会让 AuthController 同时依赖两个 Service。
     */
    public static final String[] WHITE_LIST = new String[]{
            "POST /api/v1/users",            // 顾客注册
            "POST /api/v1/users/login",      // 顾客登录
            "POST /api/v1/merchants",        // 商家注册
            "POST /api/v1/merchants/login"   // 商家登录
    };

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain filterChain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;

        if (isWhiteListed(request.getMethod(), request.getRequestURI())) {
            filterChain.doFilter(servletRequest, servletResponse);
            return;
        }

        LoginUser loginUser = resolveLoginUser(request);
        if (loginUser == null) {
            writeUnauthorized(response);
            return;
        }

        // 清理必须写在 finally：下游抛异常时同样要清，否则这条线程会带着上一个请求的身份被复用
        try {
            BaseContext.setCurrentUser(loginUser);
            filterChain.doFilter(servletRequest, servletResponse);
        } finally {
            BaseContext.remove();
        }
    }

    /**
     * 判断请求是否命中白名单。方法与路径都要匹配。
     */
    public boolean isWhiteListed(String method, String requestUri) {
        if (method == null || requestUri == null) {
            return false;
        }
        String target = method.toUpperCase() + " " + stripTrailingSlash(requestUri);
        for (String allowed : WHITE_LIST) {
            if (allowed.equals(target)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 从 Session 取登录身份。用 getSession(false)，不要因为一次未登录请求就凭空建 Session。
     */
    private LoginUser resolveLoginUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object attribute = session.getAttribute(SESSION_KEY);
        return attribute instanceof LoginUser ? (LoginUser) attribute : null;
    }

    /**
     * 直接写出 401。这里走不到 GlobalExceptionHandler，响应体只能自己拼。
     */
    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.error("未登录")));
    }

    /** "/api/v1/users/" 与 "/api/v1/users" 应当视为同一个资源 */
    private String stripTrailingSlash(String uri) {
        return uri.length() > 1 && uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
    }
}
