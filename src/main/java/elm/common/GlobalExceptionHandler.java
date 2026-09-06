package elm.common;

import elm.common.exception.BusinessException;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import org.springframework.http.HttpStatus;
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
     * 数据库唯一键冲突
     */
    @ExceptionHandler(SQLIntegrityConstraintViolationException.class)
    public ResponseEntity<Result<Object>> handleDuplicateKey(SQLIntegrityConstraintViolationException ex) {
        Result<Object> r = Result.success(null);
        r.setCode(0);
        r.setMsg("数据重复，唯一键冲突");
        return new ResponseEntity<>(r, HttpStatus.CONFLICT);
    }

    /**
     * 业务规则违反
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Object>> handleBusiness(BusinessException ex) {
        Result<Object> r = Result.success(null);
        r.setCode(0);
        r.setMsg(ex.getMessage());
        return new ResponseEntity<>(r, HttpStatus.CONFLICT);
    }

    /**
     * 唯一键冲突（业务层主动抛出）
     */
    @ExceptionHandler(DuplicateException.class)
    public ResponseEntity<Result<Object>> handleDuplicate(DuplicateException ex) {
        Result<Object> r = Result.success(null);
        r.setCode(0);
        r.setMsg(ex.getMessage());
        return new ResponseEntity<>(r, HttpStatus.CONFLICT);
    }

    /**
     * 资源不存在
     */
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Result<Object>> handleNotFound(NotFoundException ex) {
        Result<Object> r = Result.success(null);
        r.setCode(0);
        r.setMsg(ex.getMessage());
        return new ResponseEntity<>(r, HttpStatus.NOT_FOUND);
    }

    /**
     * 越权访问
     */
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Result<Object>> handleForbidden(ForbiddenException ex) {
        Result<Object> r = Result.success(null);
        r.setCode(0);
        r.setMsg(ex.getMessage());
        return new ResponseEntity<>(r, HttpStatus.FORBIDDEN);
    }

    /**
     * 手工参数校验失败
     */
    @ExceptionHandler(ParamException.class)
    public ResponseEntity<Result<Object>> handleParam(ParamException ex) {
        Result<Object> r = Result.success(null);
        r.setCode(0);
        r.setMsg(ex.getMessage());
        return new ResponseEntity<>(r, HttpStatus.BAD_REQUEST);
    }

    /**
     * Bean Validation 校验失败
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Object>> handleValidation(MethodArgumentNotValidException ex) {
        Result<Object> r = Result.success(null);
        r.setCode(0);
        r.setMsg("参数校验失败");
        return new ResponseEntity<>(r, HttpStatus.BAD_REQUEST);
    }
}
