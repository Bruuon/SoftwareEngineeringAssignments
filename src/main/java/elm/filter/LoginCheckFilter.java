package elm.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import org.springframework.stereotype.Component;

import javax.servlet.Filter;
import javax.servlet.annotation.WebFilter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

@Component 

public class LoginCheckFilter implements Filter {

    public static final String SESSION_KEY = "loginUser";

    public static final String[] WHITE_LIST = new String[]{
            "POST /api/v1/users",            // 顾客注册
            "POST /api/v1/auth/login",       // 统一登录
            "POST /api/v1/merchants"         // 商家注册
    };

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain filterChain)
            throws IOException, ServletException {
                System.out.println("=== LoginCheckFilter 执行了 ===");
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

        try {
            BaseContext.setCurrentUser(loginUser);
            filterChain.doFilter(servletRequest, servletResponse);
        } finally {
            BaseContext.remove();
        }
    }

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

    private LoginUser resolveLoginUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object attribute = session.getAttribute(SESSION_KEY);
        return attribute instanceof LoginUser ? (LoginUser) attribute : null;
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.error("未登录")));
    }

    private String stripTrailingSlash(String uri) {
        return uri.length() > 1 && uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
    }
}