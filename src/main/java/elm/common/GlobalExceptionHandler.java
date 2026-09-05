package elm.common;

import elm.common.exception.BusinessException;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLIntegrityConstraintViolationException;

/**
 * 全局异常处理器。异常与 HTTP 状态码的对应关系集中在这里，全组以此为准：
 *
 * <pre>
 * ParamException / MethodArgumentNotValidException -> 400
 * ForbiddenException                               -> 403
 * NotFoundException                                -> 404
 * BusinessException / DuplicateException           -> 409
 * SQLIntegrityConstraintViolationException         -> 409
 * </pre>
 *
 * 401 不在这里处理，由 LoginCheckFilter 直接返回（过滤器早于 DispatcherServlet 执行）。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 数据库唯一键冲突，从异常信息中解析出冲突的值回给前端。
     */
    @ExceptionHandler(SQLIntegrityConstraintViolationException.class)
    public ResponseEntity<Result<Object>> handleDuplicateKey(SQLIntegrityConstraintViolationException ex) {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 业务规则违反。
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Object>> handleBusiness(BusinessException ex) {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 唯一键冲突（业务层主动抛出，区别于数据库兜底的那条）。
     */
    @ExceptionHandler(DuplicateException.class)
    public ResponseEntity<Result<Object>> handleDuplicate(DuplicateException ex) {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 资源不存在。
     */
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Result<Object>> handleNotFound(NotFoundException ex) {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 越权访问。
     */
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Result<Object>> handleForbidden(ForbiddenException ex) {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 手工参数校验失败。
     */
    @ExceptionHandler(ParamException.class)
    public ResponseEntity<Result<Object>> handleParam(ParamException ex) {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * Bean Validation 校验失败，data 中带出所有出错的字段名。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Object>> handleValidation(MethodArgumentNotValidException ex) {
        throw new UnsupportedOperationException("待实现");
    }
}
