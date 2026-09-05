package elm.common;

/**
 * 统一返回结果。
 * 响应体固定为 code / msg / data 三个字段，不再提供动态附加字段。
 *
 * @param <T> data 的类型
 */
public class Result<T> {

    private Integer code;

    private String msg;

    private T data;

    /**
     * 构造成功响应。
     */
    public static <T> Result<T> success(T data) {
        throw new UnsupportedOperationException("待实现");
    }

    /**
     * 构造失败响应。
     */
    public static <T> Result<T> error(String msg) {
        throw new UnsupportedOperationException("待实现");
    }

    public Integer getCode() {
        return code;
    }

    public void setCode(Integer code) {
        this.code = code;
    }

    public String getMsg() {
        return msg;
    }

    public void setMsg(String msg) {
        this.msg = msg;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}
