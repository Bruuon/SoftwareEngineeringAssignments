package elm.common.exception;

/**
 * 业务规则违反 -> HTTP 409。
 * 例：库存不足、店铺打烊、商品已下架、分类下有关联数据不能删除。
 */
public class BusinessException extends BaseException {

    public BusinessException(String message) {
        super(message);
    }
}
