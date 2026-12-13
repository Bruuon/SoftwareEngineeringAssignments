package elm.shop.service.impl;

import static elm.shop.domain.CatalogStatus.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;

import elm.common.PageResult;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.shop.dto.CreateSetmealDTO;
import elm.shop.dto.SetmealDishDTO;
import elm.shop.dto.SetmealResponseDTO;
import elm.shop.dto.UpdateSetmealDTO;
import elm.shop.entity.Category;
import elm.shop.entity.Dish;
import elm.shop.entity.Setmeal;
import elm.shop.entity.SetmealDish;
import elm.shop.mapper.CategoryMapper;
import elm.shop.mapper.DishMapper;
import elm.shop.mapper.SetmealDishMapper;
import elm.shop.mapper.SetmealMapper;
import elm.shop.service.SetmealService;
import elm.shop.service.ShopService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SetmealServiceImpl implements SetmealService {

    private static final TypeReference<PageResult<SetmealResponseDTO>> SETMEAL_PAGE_TYPE =
            new TypeReference<>() {};

    private final SetmealMapper setmealMapper;

    private final SetmealDishMapper setmealDishMapper;

    private final DishMapper dishMapper;

    private final CategoryMapper categoryMapper;

    private final ShopService shopService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private elm.shop.service.ShopCatalogCache catalogCache;

    public void setCatalogCache(elm.shop.service.ShopCatalogCache catalogCache) {
        this.catalogCache = catalogCache;
    }

    @Override
    public Setmeal getById(Long setmealId) {
        if (setmealId == null) {
            throw new ParamException("套餐ID不能为空");
        }

        Setmeal setmeal = setmealMapper.selectById(setmealId);
        if (setmeal == null || Objects.equals(setmeal.getDeleted(), DELETED)) {
            return null;
        }

        return setmeal;
    }

    @Override
    public PageResult<SetmealResponseDTO> listSetmeals(
            Long shopId, boolean includeOffSale, Integer page, Integer pageSize) {
        int p = page == null || page < 1 ? 1 : page;
        int ps = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 100);

        if (!includeOffSale && catalogCache != null) {
            return catalogCache.readSetmeals(
                    shopId,
                    "list:" + p + ":" + ps,
                    SETMEAL_PAGE_TYPE,
                    () -> querySetmeals(shopId, false, p, ps));
        }
        return querySetmeals(shopId, includeOffSale, p, ps);
    }

    private PageResult<SetmealResponseDTO> querySetmeals(
            Long shopId, boolean includeOffSale, int p, int ps) {
        LambdaQueryWrapper<Setmeal> wrapper =
                new LambdaQueryWrapper<Setmeal>()
                        .eq(Setmeal::getShopId, shopId)
                        .eq(Setmeal::getDeleted, ACTIVE)
                        // 顾客只看上架；商家管理页要看到下架的
                        .eq(!includeOffSale, Setmeal::getStatus, ON_SALE)
                        .orderByDesc(Setmeal::getCreatedAt);
        Page<Setmeal> result = setmealMapper.selectPage(new Page<>(p, ps), wrapper);

        List<SetmealResponseDTO> records =
                result.getRecords() == null
                        ? Collections.emptyList()
                        : result.getRecords().stream()
                                .map(this::toResponse)
                                .collect(Collectors.toList());
        return new PageResult<>(records, result.getTotal(), p, ps);
    }

    @Override
    public SetmealResponseDTO getSetmeal(Long setmealId) {
        return toResponse(requireAlive(setmealId));
    }

    @Override
    @Transactional
    public SetmealResponseDTO createSetmeal(Long merchantId, Long shopId, CreateSetmealDTO dto) {
        shopService.assertOwnedBy(shopId, merchantId);
        String name = requireText(dto.getName(), "套餐名称不能为空");
        requirePositive(dto.getPrice());
        requireCategoryOf(shopId, dto.getCategoryId());
        requireDishesOf(shopId, dto.getDishes());
        requireNameFree(shopId, name, null);

        Setmeal setmeal = new Setmeal();
        setmeal.setShopId(shopId);
        setmeal.setCategoryId(dto.getCategoryId());
        setmeal.setName(name);
        setmeal.setPrice(dto.getPrice().setScale(2, java.math.RoundingMode.HALF_UP));
        setmeal.setImage(dto.getImage());
        setmeal.setDescription(dto.getDescription());
        // 新建默认下架，商家确认无误后再上架，避免半成品直接出现在顾客端
        setmeal.setStatus(OFF_SALE);
        setmeal.setDeleted(ACTIVE);
        setmealMapper.insert(setmeal);

        replaceDishes(setmeal.getId(), dto.getDishes());
        invalidateSetmeals(shopId);
        return toResponse(setmeal);
    }

    @Override
    @Transactional
    public SetmealResponseDTO updateSetmeal(Long merchantId, Long setmealId, UpdateSetmealDTO dto) {
        Setmeal setmeal = requireAlive(setmealId);
        shopService.assertOwnedBy(setmeal.getShopId(), merchantId);

        if (dto.getName() != null) {
            String name = requireText(dto.getName(), "套餐名称不能为空");
            requireNameFree(setmeal.getShopId(), name, setmealId);
            setmeal.setName(name);
        }
        if (dto.getPrice() != null) {
            requirePositive(dto.getPrice());
            setmeal.setPrice(dto.getPrice().setScale(2, java.math.RoundingMode.HALF_UP));
        }
        if (dto.getCategoryId() != null) {
            requireCategoryOf(setmeal.getShopId(), dto.getCategoryId());
            setmeal.setCategoryId(dto.getCategoryId());
        }
        if (dto.getImage() != null) {
            setmeal.setImage(dto.getImage());
        }
        if (dto.getDescription() != null) {
            setmeal.setDescription(dto.getDescription());
        }
        if (dto.getStatus() != null) {
            if (dto.getStatus() != OFF_SALE && dto.getStatus() != ON_SALE) {
                throw new ParamException("status 只能是 0（下架）或 1（上架）");
            }
            setmeal.setStatus(dto.getStatus());
        }
        setmealMapper.updateById(setmeal);

        // dishes 非 null 才动关系表：传空数组是"清空"，不传是"不动"
        if (dto.getDishes() != null) {
            requireDishesOf(setmeal.getShopId(), dto.getDishes());
            setmealDishMapper.delete(
                    new LambdaQueryWrapper<SetmealDish>().eq(SetmealDish::getSetmealId, setmealId));
            replaceDishes(setmealId, dto.getDishes());
        }
        invalidateSetmeals(setmeal.getShopId());
        return toResponse(setmeal);
    }

    @Override
    public void deleteSetmeal(Long merchantId, Long setmealId) {
        Setmeal setmeal = requireAlive(setmealId);
        shopService.assertOwnedBy(setmeal.getShopId(), merchantId);
        // 逻辑删除：订单明细还引用着它，物理删会撞外键；购物车里的行由购物车按"商品不存在"标记
        setmealMapper.deleteById(setmealId);
        invalidateSetmeals(setmeal.getShopId());
    }

    private void invalidateSetmeals(Long shopId) {
        if (catalogCache != null) {
            catalogCache.invalidateSetmealsAfterCommit(shopId);
        }
    }

    // ---------------- 校验 ----------------

    private Setmeal requireAlive(Long setmealId) {
        Setmeal setmeal = setmealId == null ? null : setmealMapper.selectById(setmealId);
        if (setmeal == null || Objects.equals(setmeal.getDeleted(), DELETED)) {
            throw new NotFoundException("套餐不存在");
        }
        return setmeal;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new ParamException(message);
        }
        return value.trim();
    }

    private static void requirePositive(BigDecimal price) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ParamException("套餐价格必须大于 0");
        }
    }

    /** 分类必须是本店的、未删除的套餐分类（type = 2） */
    private void requireCategoryOf(Long shopId, Long categoryId) {
        Category category = categoryId == null ? null : categoryMapper.selectById(categoryId);
        if (category == null
                || Objects.equals(category.getDeleted(), DELETED)
                || !shopId.equals(category.getShopId())) {
            throw new ParamException("分类不存在或不属于本店");
        }
        if (!Objects.equals(category.getType(), SETMEAL_CATEGORY)) {
            throw new ParamException("只能选择套餐分类");
        }
    }

    /** 每道菜必须是本店的、未删除的，份数 > 0 */
    private void requireDishesOf(Long shopId, List<SetmealDishDTO> dishes) {
        if (dishes == null || dishes.isEmpty()) {
            throw new ParamException("套餐至少要包含一道菜");
        }
        for (SetmealDishDTO item : dishes) {
            if (item.getCopies() == null || item.getCopies() <= 0) {
                throw new ParamException("菜品份数必须大于 0");
            }
            Dish dish = item.getDishId() == null ? null : dishMapper.selectById(item.getDishId());
            if (dish == null
                    || Objects.equals(dish.getDeleted(), DELETED)
                    || !shopId.equals(dish.getShopId())) {
                throw new ParamException("菜品不存在或不属于本店：" + item.getDishId());
            }
        }
    }

    /** 同店套餐名唯一；修改时排除自己 */
    private void requireNameFree(Long shopId, String name, Long excludeId) {
        int count =
                setmealMapper.selectCount(
                        new LambdaQueryWrapper<Setmeal>()
                                .eq(Setmeal::getShopId, shopId)
                                .eq(Setmeal::getName, name)
                                .eq(Setmeal::getDeleted, ACTIVE)
                                .ne(excludeId != null, Setmeal::getId, excludeId));
        if (count > 0) {
            throw new DuplicateException("套餐名称已存在");
        }
    }

    // ---------------- 组装 ----------------

    private void replaceDishes(Long setmealId, List<SetmealDishDTO> dishes) {
        int sort = 0;
        for (SetmealDishDTO item : dishes) {
            SetmealDish relation = new SetmealDish();
            relation.setSetmealId(setmealId);
            relation.setDishId(item.getDishId());
            relation.setCopies(item.getCopies());
            relation.setSort(sort++);
            setmealDishMapper.insert(relation);
        }
    }

    private SetmealResponseDTO toResponse(Setmeal setmeal) {
        List<SetmealDish> relations =
                setmealDishMapper.selectList(
                        new LambdaQueryWrapper<SetmealDish>()
                                .eq(SetmealDish::getSetmealId, setmeal.getId())
                                .orderByAsc(SetmealDish::getSort));
        if (relations.isEmpty()) {
            return SetmealResponseDTO.from(setmeal, Collections.emptyList());
        }
        List<Long> dishIds = relations.stream().map(SetmealDish::getDishId).distinct().toList();
        Map<Long, Dish> dishes = new HashMap<>();
        for (Dish dish : dishMapper.selectBatchIds(dishIds)) {
            dishes.put(dish.getId(), dish);
        }
        List<SetmealResponseDTO.Item> items = new ArrayList<>();
        for (SetmealDish relation : relations) {
            items.add(SetmealResponseDTO.Item.from(relation, dishes.get(relation.getDishId())));
        }
        return SetmealResponseDTO.from(setmeal, items);
    }
}
