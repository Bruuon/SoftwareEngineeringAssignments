package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.common.PageQuery;
import elm.common.Result;
import elm.common.exception.NotFoundException;
import elm.dto.CreateProductDTO;
import elm.dto.ProductFlavorDTO;
import elm.dto.ProductResponseDTO;
import elm.dto.UpdateProductDTO;
import elm.entity.Dish;
import elm.entity.DishFlavor;
import elm.mapper.DishFlavorMapper;
import elm.service.DishService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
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

    @Autowired
    private DishFlavorMapper dishFlavorMapper;

    @Override
    public Result<PageResult<ProductResponseDTO>> listProducts(
            Long shopId,
            Long categoryId,
            PageQuery pageQuery) {

        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        if (pageQuery == null) {
            throw new ParamException("分页参数不能为空");
        }

        pageQuery.normalize();

        LambdaQueryWrapper<Dish> wrapper =
                new LambdaQueryWrapper<>();

        wrapper.eq(Dish::getShopId, shopId)
                .eq(Dish::getStatus, 1)
                .eq(categoryId != null, Dish::getCategoryId, categoryId)
                .orderByDesc(Dish::getCreatedAt)
                .orderByDesc(Dish::getId);

        Page<Dish> page = new Page<>(
                pageQuery.getPage(),
                pageQuery.getPageSize()
        );

        dishMapper.selectPage(page, wrapper);

        List<ProductResponseDTO> responses = new ArrayList<>();

        for (Dish dish : page.getRecords()) {
            responses.add(toProductResponse(dish));
        }

        PageResult<ProductResponseDTO> pageResult =
                new PageResult<>(
                        responses,
                        page.getTotal(),
                        pageQuery.getPage(),
                        pageQuery.getPageSize()
                );

        return Result.success(pageResult);
    }

    @Override
    public Result<ProductResponseDTO> getProduct(Long productId) {
        if (productId == null) {
            throw new ParamException("商品ID不能为空");
        }

        Dish dish = getById(productId);

        if (dish == null) {
            throw new NotFoundException("商品不存在");
        }

        LambdaQueryWrapper<DishFlavor> wrapper =
                new LambdaQueryWrapper<>();

        wrapper.eq(DishFlavor::getDishId, productId)
                .orderByAsc(DishFlavor::getId);

        List<DishFlavor> flavors =
                dishFlavorMapper.selectList(wrapper);

        ProductResponseDTO response = toProductResponse(dish);
        List<ProductFlavorDTO> flavorResponses = new ArrayList<>();

        for (DishFlavor flavor : flavors) {
            flavorResponses.add(toFlavorResponse(flavor));
        }

        response.setFlavors(flavorResponses);

        return Result.success(response);
    }

    private ProductFlavorDTO toFlavorResponse(DishFlavor flavor) {
        ProductFlavorDTO dto = new ProductFlavorDTO();

        dto.setId(flavor.getId());
        dto.setName(flavor.getName());
        dto.setValue(flavor.getValue());

        return dto;
    }

    @Override
    public Result<ProductResponseDTO> createProduct(
            Long merchantId,
            Long shopId,
            CreateProductDTO dto) {

        if (dto == null) {
            throw new ParamException("商品信息不能为空");
        }

        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        if (dto.getCategoryId() == null) {
            throw new ParamException("商品分类不能为空");
        }

        if (dto.getName() == null || dto.getName().trim().isEmpty()) {
            throw new ParamException("商品名称不能为空");
        }

        if (dto.getName().trim().length() > 100) {
            throw new ParamException("商品名称长度不能超过100个字符");
        }

        if (dto.getPrice() == null) {
            throw new ParamException("商品价格不能为空");
        }

        if (dto.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ParamException("商品价格必须大于0");
        }

        if (dto.getStock() != null && dto.getStock() < 0) {
            throw new ParamException("商品库存不能小于0");
        }

        if (dto.getStatus() != null
                && dto.getStatus() != 0
                && dto.getStatus() != 1) {
            throw new ParamException("商品状态只能为0或1");
        }

        if (dto.getImage() != null && dto.getImage().length() > 255) {
            throw new ParamException(
                    "商品图片地址长度不能超过255个字符"
            );
        }

        if (dto.getDescription() != null
                && dto.getDescription().length() > 500) {
            throw new ParamException(
                    "商品描述长度不能超过500个字符"
            );
        }

        validateProductFlavors(dto.getFlavors());

        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Result<ProductResponseDTO> updateProduct(
            Long merchantId,
            Long productId,
            UpdateProductDTO dto) {

        if (dto == null) {
            throw new ParamException("商品信息不能为空");
        }

        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        if (productId == null) {
            throw new ParamException("商品ID不能为空");
        }

        boolean noFieldProvided =
                dto.getCategoryId() == null
                        && dto.getName() == null
                        && dto.getPrice() == null
                        && dto.getStock() == null
                        && dto.getImage() == null
                        && dto.getDescription() == null
                        && dto.getStatus() == null
                        && dto.getFlavors() == null;

        if (noFieldProvided) {
            throw new ParamException(
                    "至少提供一个需要修改的商品字段"
            );
        }

        if (dto.getName() != null) {
            if (dto.getName().trim().isEmpty()) {
                throw new ParamException("商品名称不能为空");
            }

            if (dto.getName().trim().length() > 100) {
                throw new ParamException(
                        "商品名称长度不能超过100个字符"
                );
            }
        }

        if (dto.getPrice() != null
                && dto.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ParamException("商品价格必须大于0");
        }

        if (dto.getStock() != null && dto.getStock() < 0) {
            throw new ParamException("商品库存不能小于0");
        }

        if (dto.getStatus() != null
                && dto.getStatus() != 0
                && dto.getStatus() != 1) {
            throw new ParamException("商品状态只能为0或1");
        }

        if (dto.getImage() != null
                && dto.getImage().length() > 255) {
            throw new ParamException(
                    "商品图片地址长度不能超过255个字符"
            );
        }

        if (dto.getDescription() != null
                && dto.getDescription().length() > 500) {
            throw new ParamException(
                    "商品描述长度不能超过500个字符"
            );
        }

        if (dto.getFlavors() != null) {
            validateProductFlavors(dto.getFlavors());
        }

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

    private void validateProductFlavors(
            List<ProductFlavorDTO> flavors) {

        if (flavors == null || flavors.isEmpty()) {
            return;
        }

        for (ProductFlavorDTO flavor : flavors) {
            if (flavor == null) {
                throw new ParamException("商品口味不能为空");
            }

            if (flavor.getName() == null
                    || flavor.getName().trim().isEmpty()) {
                throw new ParamException("口味名称不能为空");
            }

            if (flavor.getName().trim().length() > 50) {
                throw new ParamException(
                        "口味名称长度不能超过50个字符"
                );
            }

            if (flavor.getValue() == null
                    || flavor.getValue().trim().isEmpty()) {
                throw new ParamException("口味选项不能为空");
            }

            if (flavor.getValue().length() > 255) {
                throw new ParamException(
                        "口味选项长度不能超过255个字符"
                );
            }
        }
    }

    private ProductResponseDTO toProductResponse(Dish dish) {
        ProductResponseDTO dto = new ProductResponseDTO();

        dto.setId(dish.getId());
        dto.setCategoryId(dish.getCategoryId());
        dto.setName(dish.getName());
        dto.setPrice(dish.getPrice());
        dto.setStock(dish.getStock());
        dto.setImage(dish.getImage());
        dto.setDescription(dish.getDescription());
        dto.setStatus(dish.getStatus());
        dto.setCreatedAt(dish.getCreatedAt());
        dto.setUpdatedAt(dish.getUpdatedAt());

        return dto;
    }
}
