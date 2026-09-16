package elm.service;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.Result;
import elm.dto.CreateProductDTO;
import elm.dto.ProductResponseDTO;
import elm.dto.UpdateProductDTO;
import elm.entity.Dish;

public interface DishService {

    /**
     * 分页查询店铺商品。
     *
     * @param includeAllStatus true → 商家侧，返回全部商品（含下架、含逻辑删除过滤后的）；<br>
     *                         false → 顾客侧，只返回起售（status = 1）的商品
     */
    Result<PageResult<ProductResponseDTO>> listProducts(
            Long shopId,
            Long categoryId,
            PageQuery pageQuery,
            boolean includeAllStatus
    );

    Result<ProductResponseDTO> getProduct(Long productId);

    Result<ProductResponseDTO> createProduct(Long merchantId, Long shopId, CreateProductDTO dto);

    Result<ProductResponseDTO> updateProduct(Long merchantId, Long productId, UpdateProductDTO dto);

    Dish getById(Long dishId);

    void deductStock(Long dishId, int qty);

    /** 取消订单时回补库存（CR-9） */
    void restoreStock(Long dishId, int qty);

        /**
     * 商家删除菜品（逻辑删除）。
     * 只有菜品归属的商家能删。
     */
    void deleteProduct(Long merchantId, Long productId);
}