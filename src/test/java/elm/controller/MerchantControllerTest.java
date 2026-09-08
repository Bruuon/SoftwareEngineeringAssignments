package elm.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import elm.common.Result;
import elm.common.exception.DuplicateException;
import elm.common.exception.ParamException;
import elm.dto.MerchantRegisterDTO;
import elm.service.MerchantService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("商家模块 Controller 测试")
public class MerchantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MerchantService merchantService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("商家注册成功返回 201")
    void register_成功_返回201() throws Exception {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setUsername("test_merchant");
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setAddress("北京市朝阳区");

        when(merchantService.register(any(MerchantRegisterDTO.class)))
                .thenReturn(Result.success(null, "注册成功，等待管理员审核"));

        mockMvc.perform(post("/api/v1/merchants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("注册成功，等待管理员审核"));
    }

    @Test
    @DisplayName("商家注册用户名已存在返回 409")
    void register_用户名已存在_返回409() throws Exception {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setUsername("test_merchant");
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");

        when(merchantService.register(any(MerchantRegisterDTO.class)))
                .thenThrow(new DuplicateException("用户名已被注册"));

        mockMvc.perform(post("/api/v1/merchants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户名已被注册"));
    }

    @Test
    @DisplayName("商家注册密码长度不足返回 400")
    void register_密码长度不足_返回400() throws Exception {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setUsername("test_merchant");
        dto.setPassword("12345");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");

        when(merchantService.register(any(MerchantRegisterDTO.class)))
                .thenThrow(new ParamException("密码长度必须在6-20位之间"));

        mockMvc.perform(post("/api/v1/merchants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("密码长度必须在6-20位之间"));
    }

    @Test
    @DisplayName("商家注册用户名为空返回 400")
    void register_用户名为空_返回400() throws Exception {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setUsername("");
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");

        when(merchantService.register(any(MerchantRegisterDTO.class)))
                .thenThrow(new ParamException("用户名不能为空"));

        mockMvc.perform(post("/api/v1/merchants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户名不能为空"));
    }
}