package elm.service;

import elm.common.PageQuery;
import elm.common.Result;
import elm.dto.CreateProductDTO;
import elm.dto.ProductResponseDTO;
import elm.dto.UpdateProductDTO;
import elm.entity.Dish;

import elm.common.PageResult;

public interface DishService {

    Result<PageResult<ProductResponseDTO>> listProducts(
            Long shopId,
            Long categoryId,
            PageQuery pageQuery
    );

    Result<ProductResponseDTO> getProduct(Long productId);

    Result<ProductResponseDTO> createProduct(Long merchantId, Long shopId, CreateProductDTO dto);

    Result<ProductResponseDTO> updateProduct(Long merchantId, Long productId, UpdateProductDTO dto);

    Dish getById(Long dishId);

    void deductStock(Long dishId, int qty);
}
