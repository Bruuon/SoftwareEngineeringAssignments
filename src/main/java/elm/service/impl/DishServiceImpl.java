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
import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.mapper.DishMapper;
import org.springframework.beans.factory.annotation.Autowired;
import elm.common.PageResult;

@Service
public class DishServiceImpl implements DishService {

    @Autowired
    private DishMapper dishMapper;

    @Override
    public Result<PageResult<ProductResponseDTO>> listProducts(
            Long shopId,
            Long categoryId,
            PageQuery pageQuery) {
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
        if (dishId == null) {
            throw new ParamException("商品ID不能为空");
        }

        Dish dish = dishMapper.selectById(dishId);

        if (dish == null || Integer.valueOf(1).equals(dish.getIsDeleted())) {
            return null;
        }

        return dish;
    }

    @Override
    public void deductStock(Long dishId, int qty) {
        if (dishId == null) {
            throw new ParamException("商品ID不能为空");
        }

        if (qty <= 0) {
            throw new ParamException("扣减数量必须大于0");
        }

        int affectedRows = dishMapper.deductStock(dishId, qty);

        if (affectedRows == 0) {
            throw new BusinessException("商品不存在或库存不足");
        }
    }
}
