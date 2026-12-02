package elm.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.account.dto.MerchantRegisterDTO;
import elm.account.service.MerchantService;
import elm.common.GlobalExceptionHandler;
import elm.common.exception.DuplicateException;
import elm.common.exception.ParamException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@Import(GlobalExceptionHandler.class)
@WebMvcTest(MerchantController.class)
@AutoConfigureMockMvc
@DisplayName("商家模块 Controller 测试")
public class MerchantControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private MerchantService merchantService;

    @Autowired private ObjectMapper objectMapper;

    @Test
    @DisplayName("商家注册成功返回 201")
    void register_成功_返回201() throws Exception {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setContactName("张三");

        when(merchantService.register(any(MerchantRegisterDTO.class)))
                .thenReturn(elm.account.domain.RegistrationOutcome.SUBMITTED);

        mockMvc.perform(
                        post("/api/v1/merchants")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("注册成功，等待管理员审核"));
    }

    @Test
    @DisplayName("商家注册手机号已存在返回 409")
    void register_手机号已存在_返回409() throws Exception {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setContactName("张三");

        when(merchantService.register(any(MerchantRegisterDTO.class)))
                .thenThrow(new DuplicateException("手机号已被注册"));

        mockMvc.perform(
                        post("/api/v1/merchants")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("手机号已被注册"));
    }

    @Test
    @DisplayName("商家注册密码长度不足返回 400")
    void register_密码长度不足_返回400() throws Exception {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("12345");
        dto.setMerchantName("测试商家");
        dto.setPhone("13900139000");
        dto.setContactName("张三");

        when(merchantService.register(any(MerchantRegisterDTO.class)))
                .thenThrow(new ParamException("密码长度必须在6-20位之间"));

        mockMvc.perform(
                        post("/api/v1/merchants")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("密码长度必须在6-20位之间"));
    }

    @Test
    @DisplayName("商家注册手机号为空返回 400")
    void register_手机号为空_返回400() throws Exception {
        MerchantRegisterDTO dto = new MerchantRegisterDTO();
        dto.setPassword("123456");
        dto.setMerchantName("测试商家");
        dto.setPhone("");
        dto.setContactName("张三");

        when(merchantService.register(any(MerchantRegisterDTO.class)))
                .thenThrow(new ParamException("手机号不能为空"));

        mockMvc.perform(
                        post("/api/v1/merchants")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("手机号不能为空"));
    }
}
