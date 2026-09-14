package elm.service;

import elm.common.PageResult;
import elm.dto.CreateSetmealDTO;
import elm.dto.SetmealResponseDTO;
import elm.dto.UpdateSetmealDTO;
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

    /**
     * 套餐列表。顾客只看上架的；商家看本店全部（含下架）。
     */
    PageResult<SetmealResponseDTO> listSetmeals(Long shopId, boolean includeOffSale, Integer page, Integer pageSize);

    /** 套餐详情，含菜品。不存在或已删除 404 */
    SetmealResponseDTO getSetmeal(Long setmealId);

    /**
     * 商家新建套餐，初始下架。
     * 名称店内唯一 409；分类需为本店套餐分类、菜品需为本店菜品，否则 400；非本店 403。
     */
    SetmealResponseDTO createSetmeal(Long merchantId, Long shopId, CreateSetmealDTO dto);

    /** 商家修改套餐。dishes 非 null 时整体替换 */
    SetmealResponseDTO updateSetmeal(Long merchantId, Long setmealId, UpdateSetmealDTO dto);

    /** 商家删除套餐（逻辑删除）。已在购物车里的行由购物车按"商品不存在"标记不可下单 */
    void deleteSetmeal(Long merchantId, Long setmealId);
}
