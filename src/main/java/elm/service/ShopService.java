package elm.service;

import elm.entity.Shop;

/**
 * 店铺服务。归属 M2 店铺模块。
 *
 * 本接口由 M5/M6 先行定义以解除编译依赖，M2 负责人可自由增补方法，
 * 但已列出的签名不要改动——M5/M6 的 mock 依赖它们。
 */
public interface ShopService {

    /**
     * 按 id 查店铺，不存在返回 null。
     * M5/M6 用它读 auditStatus / businessStatus / platformStatus 判断能否下单。
     */
    Shop getById(Long shopId);
}
