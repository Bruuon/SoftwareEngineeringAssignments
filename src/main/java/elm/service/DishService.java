package elm.service;

import elm.entity.Dish;

/**
 * 菜品服务。归属 M4 商品模块。
 *
 * 本接口由 M5/M6 先行定义以解除编译依赖，M4 负责人可自由增补方法，
 * 但已列出的签名不要改动——M5/M6 的 mock 依赖它们。
 */
public interface DishService {

    /**
     * 按 id 查菜品，不存在或已逻辑删除返回 null。
     * M5/M6 用它读 shopId / name / image / price / stock / status。
     */
    Dish getById(Long dishId);

    /**
     * 扣减库存。下单时在事务内调用。
     *
     * @throws elm.common.exception.BusinessException 库存不足时抛出，调用方不再重复判断
     */
    void deductStock(Long dishId, int quantity);
}
