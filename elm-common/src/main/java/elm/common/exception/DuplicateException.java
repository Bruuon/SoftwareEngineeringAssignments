package elm.common.exception;

/**
 * 唯一键冲突 -> HTTP 409。
 * 例：手机号已注册、同商家下店铺重名。
 */
public class DuplicateException extends BaseException {

    public DuplicateException(String message) {
        super(message);
    }
}
