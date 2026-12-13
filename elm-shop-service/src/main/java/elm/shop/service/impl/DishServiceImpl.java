package elm.shop.service.impl;

import static elm.shop.domain.CatalogStatus.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.exception.BusinessException;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.shop.domain.ProductChanges;
import elm.shop.domain.ProductValidation;
import elm.shop.dto.CreateProductDTO;
import elm.shop.dto.ProductFlavorDTO;
import elm.shop.dto.ProductResponseDTO;
import elm.shop.dto.UpdateProductDTO;
import elm.shop.entity.Category;
import elm.shop.entity.Dish;
import elm.shop.mapper.CategoryMapper;
import elm.shop.mapper.DishMapper;
import elm.shop.service.DishService;
import elm.shop.service.ProductFlavors;
import elm.shop.service.ShopService;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@lombok.extern.slf4j.Slf4j
@Service
@RequiredArgsConstructor
public class DishServiceImpl implements DishService {

    private static final TypeReference<PageResult<ProductResponseDTO>> PRODUCT_PAGE_TYPE =
            new TypeReference<>() {};

    private final DishMapper dishMapper;

    private final ProductFlavors flavors;

    private final CategoryMapper categoryMapper;

    private final ShopService shopService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private elm.shop.service.ShopCatalogCache catalogCache;

    public void setCatalogCache(elm.shop.service.ShopCatalogCache catalogCache) {
        this.catalogCache = catalogCache;
    }

    @Override
    public PageResult<ProductResponseDTO> listProducts(
            Long shopId, Long categoryId, PageQuery pageQuery, boolean includeAllStatus) {

        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        if (pageQuery == null) {
            throw new ParamException("分页参数不能为空");
        }

        pageQuery.normalize();

        if (!includeAllStatus && catalogCache != null) {
            String subKey =
                    "list:"
                            + (categoryId == null ? "all" : categoryId)
                            + ":"
                            + pageQuery.getPage()
                            + ":"
                            + pageQuery.getPageSize();
            return catalogCache.readProducts(
                    shopId,
                    subKey,
                    PRODUCT_PAGE_TYPE,
                    () -> queryProducts(shopId, categoryId, pageQuery, false));
        }

        return queryProducts(shopId, categoryId, pageQuery, includeAllStatus);
    }

    private PageResult<ProductResponseDTO> queryProducts(
            Long shopId, Long categoryId, PageQuery pageQuery, boolean includeAllStatus) {
        LambdaQueryWrapper<Dish> wrapper = new LambdaQueryWrapper<>();

        wrapper.eq(Dish::getShopId, shopId)
                // 商家侧 includeAllStatus=true：不过滤 status，返回全部（含下架）
                // 顾客侧 includeAllStatus=false：只返回起售商品
                .eq(!includeAllStatus, Dish::getStatus, ON_SALE)
                .eq(categoryId != null, Dish::getCategoryId, categoryId)
                .orderByDesc(Dish::getCreatedAt)
                .orderByDesc(Dish::getId);

        Page<Dish> page = new Page<>(pageQuery.getPage(), pageQuery.getPageSize());

        dishMapper.selectPage(page, wrapper);

        List<ProductResponseDTO> responses = new ArrayList<>();

        for (Dish dish : page.getRecords()) {
            rememberDish(dish.getId(), shopId);
            responses.add(ProductResponseDTO.from(dish));
        }

        return new PageResult<>(
                responses, page.getTotal(), pageQuery.getPage(), pageQuery.getPageSize());
    }

    @Override
    public ProductResponseDTO getProduct(Long productId) {
        if (productId == null) {
            throw new ParamException("商品ID不能为空");
        }

        Dish dish = getById(productId);

        if (dish == null) {
            throw new NotFoundException("商品不存在");
        }

        rememberDish(dish.getId(), dish.getShopId());
        ProductResponseDTO response = ProductResponseDTO.from(dish);
        response.setFlavors(flavors.list(productId));
        return response;
    }

    @Override
    @Transactional
    public ProductResponseDTO createProduct(Long merchantId, Long shopId, CreateProductDTO dto) {

        ProductValidation.validateCreate(merchantId, shopId, dto);

        shopService.assertOwnedBy(shopId, merchantId);
        requireDishCategory(dto.getCategoryId(), shopId);

        Dish dish = ProductChanges.create(shopId, dto);

        List<ProductFlavorDTO> flavorResponses;

        try {
            int affectedRows = dishMapper.insert(dish);

            if (affectedRows != 1) {
                throw new BusinessException("商品创建失败");
            }

            flavorResponses = flavors.save(dish.getId(), dto.getFlavors());
        } catch (DuplicateKeyException exception) {
            throw new DuplicateException("商品名称或口味名称已存在");
        }

        ProductResponseDTO response = ProductResponseDTO.from(dish);
        response.setFlavors(flavorResponses);
        rememberDish(dish.getId(), shopId);
        invalidateShopProducts(shopId, false);

        return response;
    }

    @Override
    @Transactional
    public ProductResponseDTO updateProduct(Long merchantId, Long productId, UpdateProductDTO dto) {

        ProductValidation.validateUpdate(merchantId, productId, dto);

        // 与下单扣库存竞争时先锁定菜品，避免编辑名称时写回旧库存。
        Dish dish = dishMapper.lockById(productId);

        if (dish == null) {
            throw new NotFoundException("商品不存在");
        }

        shopService.assertOwnedBy(dish.getShopId(), merchantId);

        if (dto.getCategoryId() != null) {
            requireDishCategory(dto.getCategoryId(), dish.getShopId());
            dish.setCategoryId(dto.getCategoryId());
        }

        ProductChanges.apply(dish, dto);

        List<ProductFlavorDTO> flavorResponses;

        try {
            int affectedRows = dishMapper.updateById(dish);

            if (affectedRows != 1) {
                throw new BusinessException("商品修改失败");
            }

            if (dto.getFlavors() == null) {
                flavorResponses = flavors.list(productId);
            } else {
                flavors.delete(productId);
                flavorResponses = flavors.save(productId, dto.getFlavors());
            }
        } catch (DuplicateKeyException exception) {
            throw new DuplicateException("商品名称或口味名称已存在");
        }

        ProductResponseDTO response = ProductResponseDTO.from(dish);
        response.setFlavors(flavorResponses);
        rememberDish(dish.getId(), dish.getShopId());
        invalidateShopProducts(dish.getShopId(), true);

        return response;
    }

    @Override
    public Dish getById(Long dishId) {
        if (dishId == null) {
            throw new ParamException("商品ID不能为空");
        }

        Dish dish = dishMapper.selectById(dishId);

        if (dish == null || Objects.equals(dish.getDeleted(), DELETED)) {
            return null;
        }

        return dish;
    }

    @Override
    @Transactional
    public void restoreStock(Long dishId, int qty) {
        if (dishId == null) {
            throw new ParamException("商品ID不能为空");
        }
        if (qty <= 0) {
            throw new ParamException("回补数量必须大于0");
        }
        // 菜品被逻辑删除时不回补：已删除的菜品不再销售，库存无意义
        if (dishMapper.restoreStock(dishId, qty) == 0) {
            throw new BusinessException("商品不存在，库存未回补");
        }
        invalidateDishProducts(dishId);
        log.info("回补菜品库存，菜品 {}，数量 {}", dishId, qty);
    }

    @Override
    @Transactional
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
        invalidateDishProducts(dishId);
        log.info("扣减菜品库存，菜品 {}，数量 {}", dishId, qty);
    }

    private void requireDishCategory(Long categoryId, Long shopId) {
        Category category = categoryMapper.selectById(categoryId);

        if (category == null || Objects.equals(category.getDeleted(), DELETED)) {
            throw new NotFoundException("分类不存在");
        }

        if (!shopId.equals(category.getShopId())) {
            throw new ForbiddenException("分类不属于当前店铺");
        }

        if (!Objects.equals(category.getType(), DISH_CATEGORY)) {
            throw new BusinessException("商品只能选择菜品分类");
        }
    }

    @Override
    public void deleteProduct(Long merchantId, Long productId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (productId == null) {
            throw new ParamException("商品ID不能为空");
        }

        Dish dish = getById(productId);
        if (dish == null) {
            throw new NotFoundException("商品不存在");
        }

        shopService.assertOwnedBy(dish.getShopId(), merchantId);

        // 用 deleteById，MyBatis-Plus 的 @TableLogic 会自动转成 UPDATE ... SET is_deleted=1
        dishMapper.deleteById(productId);
        invalidateShopProducts(dish.getShopId(), true);
    }

    private void rememberDish(Long dishId, Long shopId) {
        if (catalogCache != null) {
            catalogCache.rememberDishShop(dishId, shopId);
        }
    }

    private void invalidateShopProducts(Long shopId, boolean includeSetmeals) {
        if (catalogCache != null && shopId != null) {
            catalogCache.invalidateProductsAfterCommit(shopId);
            if (includeSetmeals) {
                catalogCache.invalidateSetmealsAfterCommit(shopId);
            }
        }
    }

    private void invalidateDishProducts(Long dishId) {
        if (catalogCache == null || dishId == null) {
            return;
        }
        Long shopId = catalogCache.findRememberedShopId(dishId);
        if (shopId == null) {
            Dish dish = dishMapper.selectById(dishId);
            if (dish != null) {
                shopId = dish.getShopId();
                catalogCache.rememberDishShop(dishId, shopId);
            }
        }
        if (shopId != null) {
            catalogCache.invalidateProductsAfterCommit(shopId);
        }
    }
}
