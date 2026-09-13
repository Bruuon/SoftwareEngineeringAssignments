package elm.common.exception;

/**
 * 所有自定义业务异常的父类，便于全局异常处理器统一兜底。
 */
public abstract class BaseException extends RuntimeException {

    protected BaseException(String message) {
        super(message);
    }
}
