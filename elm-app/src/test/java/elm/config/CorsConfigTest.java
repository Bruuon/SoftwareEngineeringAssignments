package elm.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CORS 配置测试。加载完整过滤器链，专门验证预检请求能越过 LoginCheckFilter——
 * 浏览器的 OPTIONS 预检不带 Session，若被登录校验拦成 401，前端所有跨域调用都会失败。
 */
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("CORS 跨域配置")
class CorsConfigTest {

    private static final String DEV_ORIGIN = "http://localhost:5173";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("前端开发地址的预检请求放行，并允许携带凭证")
    void preflight_allowsDevOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/orders")
                        .header(HttpHeaders.ORIGIN, DEV_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, DEV_ORIGIN))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    @DisplayName("预检请求不受登录校验拦截")
    void preflight_bypassesLoginCheck() throws Exception {
        // 不带 Session：若 CORS 过滤器排在登录校验之后，这里会收到 401
        mockMvc.perform(options("/api/v1/orders")
                        .header(HttpHeaders.ORIGIN, DEV_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("局域网内的前端地址按通配模式放行，响应回显具体 Origin")
    void preflight_allowsLanOrigin() throws Exception {
        String lanOrigin = "http://172.20.10.3:5173";
        mockMvc.perform(options("/api/v1/orders")
                        .header(HttpHeaders.ORIGIN, lanOrigin)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, lanOrigin))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    @DisplayName("未登记的来源被拒绝")
    void preflight_rejectsUnknownOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/orders")
                        .header(HttpHeaders.ORIGIN, "http://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }
}
