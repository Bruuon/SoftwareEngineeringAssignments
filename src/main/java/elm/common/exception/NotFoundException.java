package elm.common.exception;

/**
 * 资源不存在 -> HTTP 404。
 */
public class NotFoundException extends BaseException {

    public NotFoundException(String message) {
        super(message);
    }
}
