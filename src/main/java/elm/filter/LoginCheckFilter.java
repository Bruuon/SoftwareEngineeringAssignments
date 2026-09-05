package elm.filter;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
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

    /** 无需登录即可访问的路径 */
    public static final String[] WHITE_LIST = new String[]{
            "/api/v1/users/login",
            "/api/v1/merchants/login"
    };

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain filterChain)
            throws IOException, ServletException {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 判断请求路径是否命中白名单。
     */
    public boolean isWhiteListed(String requestUri) {
        throw new UnsupportedOperationException("待实现");
    }
}
