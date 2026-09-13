package elm.common;

import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("全局异常处理器 GlobalExceptionHandler")
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("数据库唯一键冲突返回 409，错误信息带出冲突值")
    void handleDuplicateKey_returns409() {
        SQLIntegrityConstraintViolationException ex = new SQLIntegrityConstraintViolationException(
                "Duplicate entry 'zhangsan' for key 'uk_username'");

        ResponseEntity<Result<Object>> response = handler.handleDuplicateKey(ex);

        assertEquals(409, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().getMsg().contains("zhangsan"),
                "错误信息应带出冲突的值，便于前端提示，实际为：" + response.getBody().getMsg());
    }

    @Test
    @DisplayName("业务规则违反返回 409，业务提示原样透传")
    void handleBusiness_returns409() {
        BusinessException ex = new BusinessException("库存不足，无法下单");

        ResponseEntity<Result<Object>> response = handler.handleBusiness(ex);

        assertEquals(409, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        assertEquals("库存不足，无法下单", response.getBody().getMsg(),
                "业务异常的提示语应原样透传，不要被改写成通用文案");
    }

    @Test
    @DisplayName("资源不存在返回 404")
    void handleNotFound_returns404() {
        NotFoundException ex = new NotFoundException("菜品不存在");

        ResponseEntity<Result<Object>> response = handler.handleNotFound(ex);

        assertEquals(404, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        assertEquals("菜品不存在", response.getBody().getMsg());
    }

    @Test
    @DisplayName("越权访问返回 403")
    void handleForbidden_returns403() {
        ForbiddenException ex = new ForbiddenException("无权操作该店铺");

        ResponseEntity<Result<Object>> response = handler.handleForbidden(ex);

        assertEquals(403, response.getStatusCodeValue());
    }

    @Test
    @DisplayName("手工参数校验失败返回 400")
    void handleParam_returns400() {
        ParamException ex = new ParamException("pageSize 必须在 1 到 100 之间");

        ResponseEntity<Result<Object>> response = handler.handleParam(ex);

        assertEquals(400, response.getStatusCodeValue());
    }

    @Test
    @DisplayName("Bean Validation 失败返回 400，data 中列出所有出错字段名")
    void handleValidation_returns400WithFields() {
        BindingResult bindingResult = mock(BindingResult.class);
        when(bindingResult.getFieldErrors()).thenReturn(Arrays.asList(
                new FieldError("userRegisterDTO", "phone", "手机号不能为空"),
                new FieldError("userRegisterDTO", "password", "密码长度必须在 6 到 20 之间")));
        MethodArgumentNotValidException ex =
                new MethodArgumentNotValidException(mock(MethodParameter.class), bindingResult);

        ResponseEntity<Result<Object>> response = handler.handleValidation(ex);

        assertEquals(400, response.getStatusCodeValue());
        assertNotNull(response.getBody());
        String body = String.valueOf(response.getBody().getData());
        assertTrue(body.contains("phone") && body.contains("password"),
                "data 中应列出全部出错字段名，便于前端逐字段标红，实际为：" + body);
    }
}
