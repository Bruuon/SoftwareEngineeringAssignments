package elm.config;

import elm.filter.LoginCheckFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

/**
 * Web 层组件注册。
 *
 * 过滤器是 Servlet 规范的对象，Spring 不会因为一个类 implements Filter 就自动使用它，
 * 必须显式登记进 Tomcat 的过滤器链，这就是这个类存在的唯一理由。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** 前端开发地址，逗号分隔，支持 * 通配（如 http://192.168.*.*:5173）；带凭证时不能用单独的 * */
    @Value("${elm.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
    private List<String> allowedOrigins;

    @Value("${elm.upload.directory:uploads/images}")
    private String uploadDirectory;

    /**
     * CORS 过滤器必须排在登录校验之前。
     * 浏览器的 OPTIONS 预检不带 Session，若先到 LoginCheckFilter 会被拦成 401，
     * 前端所有跨域请求都发不出去。CorsFilter 处理完预检会直接返回，不再往下走。
     */
    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter() {
        CorsConfiguration config = new CorsConfiguration();
        // 用模式而不是精确值：手机经局域网访问时 Origin 是 http://192.168.x.x:5173 这类地址，
        // 精确列表列不完。setAllowedOriginPatterns 在带凭证时也允许通配，响应里回显具体 Origin
        config.setAllowedOriginPatterns(allowedOrigins);
        config.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(Arrays.asList("*"));
        // 登录态靠 Session Cookie，跨域必须允许携带凭证
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);

        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new CorsFilter(source));
        registration.addUrlPatterns("/api/*");
        registration.setOrder(0);
        registration.setName("corsFilter");
        return registration;
    }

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

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Paths.get(uploadDirectory).toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/uploads/images/**")
                .addResourceLocations(location);
    }
}
