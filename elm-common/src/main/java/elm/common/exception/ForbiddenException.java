package elm.common.exception;

/**
 * 越权访问 -> HTTP 403。
 * 例：改别家店铺的菜品、取别人购物车里的行。
 */
public class ForbiddenException extends BaseException {

    public ForbiddenException(String message) {
        super(message);
    }
}
