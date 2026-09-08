package elm.service.impl;

import elm.common.PageQuery;
import elm.common.Result;
import elm.dto.CreateProductDTO;
import elm.dto.ProductResponseDTO;
import elm.dto.UpdateProductDTO;
import elm.entity.Dish;
import elm.service.DishService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DishServiceImpl implements DishService {

    @Override
    public Result<List<ProductResponseDTO>> listProducts(Long shopId, Long categoryId, PageQuery pageQuery) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Result<ProductResponseDTO> getProduct(Long productId) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Result<ProductResponseDTO> createProduct(Long merchantId, Long shopId, CreateProductDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Result<ProductResponseDTO> updateProduct(Long merchantId, Long productId, UpdateProductDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Dish getById(Long dishId) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void deductStock(Long dishId, int qty) {
        throw new UnsupportedOperationException("待实现");
    }
}
