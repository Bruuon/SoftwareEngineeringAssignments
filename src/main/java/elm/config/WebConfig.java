package elm.config;

import elm.filter.LoginCheckFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Web 层组件注册。
 *
 * 过滤器是 Servlet 规范的对象，Spring 不会因为一个类 implements Filter 就自动使用它，
 * 必须显式登记进 Tomcat 的过滤器链，这就是这个类存在的唯一理由。
 */
@Configuration
public class WebConfig {

    /**
     * 登记登录校验过滤器。
     *
     * 只拦 /api/v1/*：静态资源、以后可能加的接口文档页不受影响。
     * order 设为 1，将来若有别的过滤器（如请求日志），靠这个值排先后。
     */
    @Bean
    public FilterRegistrationBean<LoginCheckFilter> loginCheckFilter() {
        FilterRegistrationBean<LoginCheckFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new LoginCheckFilter());
        registration.addUrlPatterns("/api/v1/*");
        registration.setOrder(1);
        registration.setName("loginCheckFilter");
        return registration;
    }
}
