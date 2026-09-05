package elm.common.exception;

/**
 * 参数不合法 -> HTTP 400。
 * 用于 Bean Validation 之外的手工校验，例如分页参数越界。
 */
public class ParamException extends BaseException {

    public ParamException(String message) {
        super(message);
    }
}
