package elm.common;

/**
 * 基于 ThreadLocal 保存当前请求的登录身份。
 * 由 LoginCheckFilter 在放行前写入、请求结束后清理。
 */
public final class BaseContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private BaseContext() {
    }

    public static void setCurrentUser(LoginUser loginUser) {
        throw new UnsupportedOperationException("待实现");
    }

    public static LoginUser getCurrentUser() {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 取当前登录 id，未登录返回 null。
     */
    public static Long getCurrentId() {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 清理 ThreadLocal。必须在请求结束时调用，否则线程复用会串号。
     */
    public static void remove() {
        throw new UnsupportedOperationException("待实现");
    }
}
