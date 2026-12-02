package elm.common.exception;

public class DependencyUnavailableException extends BaseException {
    public DependencyUnavailableException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }
}
