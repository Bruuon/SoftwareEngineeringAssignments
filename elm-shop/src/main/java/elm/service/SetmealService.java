package elm.service;

import elm.entity.Setmeal;

/**
 * 套餐服务。归属 M4 商品模块。
 *
 * 套餐表没有 stock 列，阶段一套餐不校验、不扣库存，因此这里没有 deductStock。
 * 本接口由 M5/M6 先行定义以解除编译依赖，签名不要改动。
 */
public interface SetmealService {

    /**
     * 按 id 查套餐，不存在或已逻辑删除返回 null。
     * M5/M6 用它读 shopId / name / image / price / status。
     */
    Setmeal getById(Long setmealId);
}
