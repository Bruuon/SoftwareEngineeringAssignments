package elm.common;

/**
 * 基于 ThreadLocal 保存当前请求的登录身份。
 * 由 LoginCheckFilter 在放行前写入、请求结束后清理。
 *
 * Service 层需要「当前是谁在调用」时读这里，不要去碰 HttpSession——
 * Service 一旦依赖 Web 层对象就没法单测了。
 */
public final class BaseContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private BaseContext() {
    }

    public static void setCurrentUser(LoginUser loginUser) {
        HOLDER.set(loginUser);
    }

    public static LoginUser getCurrentUser() {
        return HOLDER.get();
    }

    /**
     * 取当前登录 id，未登录返回 null。
     */
    public static Long getCurrentId() {
        LoginUser loginUser = HOLDER.get();
        return loginUser == null ? null : loginUser.getId();
    }

    /**
     * 清理 ThreadLocal。必须在请求结束时调用，否则线程复用会串号。
     */
    public static void remove() {
        HOLDER.remove();
    }
}
