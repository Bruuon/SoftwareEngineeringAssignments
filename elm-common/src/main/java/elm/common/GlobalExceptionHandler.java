package elm.common;

import elm.common.exception.BusinessException;
import elm.common.exception.DependencyUnavailableException;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLIntegrityConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
 * 401 不在这里处理，由 IdentityFilter 直接返回（过滤器早于 DispatcherServlet 执行）。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DependencyUnavailableException.class)
    public ResponseEntity<Result<Object>> handleUnavailable(DependencyUnavailableException ex) {
        LOG.warn("服务间调用失败", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Result.error("下游服务暂时不可用"));
    }

    /** 匹配 MySQL 的 "Duplicate entry 'xxx' for key 'yyy'"，取出冲突的值 */
    private static final Pattern DUPLICATE_ENTRY = Pattern.compile("Duplicate entry '(.+?)'");

    /** 数据库唯一键冲突。 把 MySQL 报文里的冲突值提出来，前端才能提示「zhangsan 已被占用」而不是干巴巴一句「数据重复」。 */
    @ExceptionHandler(SQLIntegrityConstraintViolationException.class)
    public ResponseEntity<Result<Object>> handleDuplicateKey(
            SQLIntegrityConstraintViolationException ex) {
        String msg = "数据已存在，唯一键冲突";
        Matcher matcher = DUPLICATE_ENTRY.matcher(String.valueOf(ex.getMessage()));
        if (matcher.find()) {
            msg = "「" + matcher.group(1) + "」已存在，请换一个";
        }
        return new ResponseEntity<>(Result.error(msg), HttpStatus.CONFLICT);
    }

    /** 业务规则违反 */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Object>> handleBusiness(BusinessException ex) {
        return new ResponseEntity<>(Result.error(ex.getMessage()), HttpStatus.CONFLICT);
    }

    /** 唯一键冲突（业务层主动抛出） */
    @ExceptionHandler(DuplicateException.class)
    public ResponseEntity<Result<Object>> handleDuplicate(DuplicateException ex) {
        return new ResponseEntity<>(Result.error(ex.getMessage()), HttpStatus.CONFLICT);
    }

    /** 资源不存在 */
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Result<Object>> handleNotFound(NotFoundException ex) {
        return new ResponseEntity<>(Result.error(ex.getMessage()), HttpStatus.NOT_FOUND);
    }

    /** 越权访问 */
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Result<Object>> handleForbidden(ForbiddenException ex) {
        return new ResponseEntity<>(Result.error(ex.getMessage()), HttpStatus.FORBIDDEN);
    }

    /** 手工参数校验失败 */
    @ExceptionHandler(ParamException.class)
    public ResponseEntity<Result<Object>> handleParam(ParamException ex) {
        return new ResponseEntity<>(Result.error(ex.getMessage()), HttpStatus.BAD_REQUEST);
    }

    /** Bean Validation 校验失败。 data 里放「字段名 -> 提示语」，前端才能逐字段标红，而不是弹一句笼统的「参数错误」。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(fieldError.getField(), fieldError.getDefaultMessage());
        }
        Result<Object> result = Result.error("参数校验失败");
        result.setData(fieldErrors);
        return new ResponseEntity<>(result, HttpStatus.BAD_REQUEST);
    }
}
