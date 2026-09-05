package elm.common;

/**
 * 业务响应码。
 * 注意：这里是「业务码」，与 HTTP 状态码是两回事——
 * HTTP 状态码由 GlobalExceptionHandler 决定，业务码只用于前端判断成败。
 */
public final class ResultCode {

    /** 成功 */
    public static final Integer SUCCESS = 1;

    /** 失败 */
    public static final Integer FAIL = 0;

    private ResultCode() {
    }
}
