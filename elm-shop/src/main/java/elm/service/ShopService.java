package elm.service;

import elm.common.PageResult;
import elm.dto.ShopCreateDTO;
import elm.dto.ShopListItemDTO;
import elm.dto.ShopResponseDTO;
import elm.dto.ShopUpdateDTO;
import elm.entity.Shop;

import java.util.List;

public interface ShopService {

    // ===== M2 核心功能 =====

    /**
     * 商家创建店铺
     */
    Long createShop(ShopCreateDTO dto, Long merchantId);

    /**
     * 修改店铺信息
     */
    void updateShop(ShopUpdateDTO dto, Long shopId, Long merchantId);

    /**
     * 临时闭店
     */
    void closeShop(Long shopId, Long merchantId);

    /**
     * 恢复营业
     */
    void openShop(Long shopId, Long merchantId);

    /**
     * 商家店铺列表
     */
    List<ShopResponseDTO> getShopList(Long merchantId);

    /**
     * 查询全部店铺（供管理员审核列表用）
     */
    List<ShopResponseDTO> listAll();

    /**
     * 管理员审核店铺
     */
    void auditShop(Long shopId, Integer status, String reason);


    // ===== M3/M4/M5/M6 依赖方法 =====

    /**
     * 根据店铺ID查询店铺（供 M5/M6 调用）
     */
    Shop getById(Long shopId);

    /**
     * 校验店铺是否属于当前商家（供 M3/M4/M5/M6 统一调用）
     *
     * 约定行为：
     * 1. shopId 或 merchantId 为空：抛 ParamException；
     * 2. 店铺不存在：抛 NotFoundException；
     * 3. 店铺存在但不属于该商家：抛 ForbiddenException；
     * 4. 店铺属于该商家：正常返回，不修改任何数据；
     * 5. 只校验归属，不要求店铺处于营业状态；
     * 6. 已关店仍然属于原商家，归属校验本身可以通过；
     * 7. 能否新增分类、商品等状态限制，由具体业务 Service 判断；
     * 8. merchantId 从 BaseContext 获取，不通过前端请求体接收。
     */
    void assertOwnedBy(Long shopId, Long merchantId);

    /**
     * 获取商家名下的店铺（归属校验 + 返回店铺实体）
     * 供 M3/M4 在修改前获取店铺完整信息
     */
    Shop getOwnedShop(Long shopId, Long merchantId);

    /**
     * 校验店铺是否可下单（营业中 + 启用）
     * M6 提交订单前调用
     */
    void assertShopAvailable(Long shopId);

    /**
     * 判断店铺当前是否可下单，不抛异常。
     *
     * 与 assertShopAvailable 共用同一条规则，只是返回形态不同：
     * 需要拦截时用 assert 版本，需要打标（如购物车列表逐店标记能否结算）时用本方法——
     * 一家店打烊不应该让整个购物车接口失败。
     */
    boolean isAvailable(Long shopId);

    /**
     * 获取店铺名称（供 M5/M6 展示）
     */
    String getShopName(Long shopId);

    /**
     * 顾客侧店铺列表。
     *
     * 可见规则：
     * - auditStatus = 1（审核通过）
     * - platformStatus = 1（平台启用）
     * - businessStatus != 3（排除已关店）
     *
     * @param status 按经营状态筛选，可选。传 0/1/2 过滤，不传返回全部可见店铺。
     */
    PageResult<ShopListItemDTO> listAvailableShops(Integer status, Integer page, Integer pageSize);


        /**
     * 顾客查看店铺详情。
     *
     * 可见规则与列表一致：审核通过 + 平台启用 + 未关店。
     * 店铺不符合可见规则时抛 NotFoundException（对顾客来说，看不到的店等于不存在）。
     */
    ShopListItemDTO getCustomerShopDetail(Long shopId);
}