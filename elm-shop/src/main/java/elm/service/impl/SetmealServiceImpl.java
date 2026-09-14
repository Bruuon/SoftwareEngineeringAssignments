package elm.service.impl;

import elm.common.exception.ParamException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.common.PageResult;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.dto.CreateSetmealDTO;
import elm.dto.SetmealDishDTO;
import elm.dto.SetmealResponseDTO;
import elm.dto.UpdateSetmealDTO;
import elm.entity.Category;
import elm.entity.Dish;
import elm.entity.Setmeal;
import elm.entity.SetmealDish;
import elm.mapper.CategoryMapper;
import elm.mapper.DishMapper;
import elm.mapper.SetmealDishMapper;
import elm.service.ShopService;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import elm.mapper.SetmealMapper;
import elm.service.SetmealService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 占位实现，供 Spring 装配与 M5/M6 编译使用。
 * M4 商品模块负责人接手后请整体替换本类。
 */
@Service
public class SetmealServiceImpl implements SetmealService {

    @Autowired
    private SetmealMapper setmealMapper;

    @Autowired
    private SetmealDishMapper setmealDishMapper;

    @Autowired
    private DishMapper dishMapper;

    @Autowired
    private CategoryMapper categoryMapper;

    @Autowired
    private ShopService shopService;

    @Override
    public Setmeal getById(Long setmealId) {
        if (setmealId == null) {
            throw new ParamException("套餐ID不能为空");
        }

        Setmeal setmeal = setmealMapper.selectById(setmealId);
        if (setmeal == null || Integer.valueOf(1).equals(setmeal.getIsDeleted())) {
            return null;
        }

        return setmeal;
    }

    @Override
    public PageResult<SetmealResponseDTO> listSetmeals(Long shopId, boolean includeOffSale, Integer page, Integer pageSize) {
        int p = page == null || page < 1 ? 1 : page;
        int ps = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 100);

        LambdaQueryWrapper<Setmeal> wrapper = new LambdaQueryWrapper<Setmeal>()
                .eq(Setmeal::getShopId, shopId)
                .eq(Setmeal::getIsDeleted, 0)
                // 顾客只看上架；商家管理页要看到下架的
                .eq(!includeOffSale, Setmeal::getStatus, 1)
                .orderByDesc(Setmeal::getCreatedAt);
        Page<Setmeal> result = setmealMapper.selectPage(new Page<>(p, ps), wrapper);

        List<SetmealResponseDTO> records = result.getRecords() == null
                ? Collections.emptyList()
                : result.getRecords().stream().map(this::toResponse).collect(Collectors.toList());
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
        setmeal.setPrice(dto.getPrice());
        setmeal.setImage(dto.getImage());
        setmeal.setDescription(dto.getDescription());
        // 新建默认下架，商家确认无误后再上架，避免半成品直接出现在顾客端
        setmeal.setStatus(0);
        setmeal.setIsDeleted(0);
        setmealMapper.insert(setmeal);

        replaceDishes(setmeal.getId(), dto.getDishes());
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
            setmeal.setPrice(dto.getPrice());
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
            if (dto.getStatus() != 0 && dto.getStatus() != 1) {
                throw new ParamException("status 只能是 0（下架）或 1（上架）");
            }
            setmeal.setStatus(dto.getStatus());
        }
        setmealMapper.updateById(setmeal);

        // dishes 非 null 才动关系表：传空数组是"清空"，不传是"不动"
        if (dto.getDishes() != null) {
            requireDishesOf(setmeal.getShopId(), dto.getDishes());
            setmealDishMapper.delete(new LambdaQueryWrapper<SetmealDish>().eq(SetmealDish::getSetmealId, setmealId));
            replaceDishes(setmealId, dto.getDishes());
        }
        return toResponse(setmeal);
    }

    @Override
    public void deleteSetmeal(Long merchantId, Long setmealId) {
        Setmeal setmeal = requireAlive(setmealId);
        shopService.assertOwnedBy(setmeal.getShopId(), merchantId);
        // 逻辑删除：订单明细还引用着它，物理删会撞外键；购物车里的行由购物车按"商品不存在"标记
        setmeal.setIsDeleted(1);
        setmealMapper.updateById(setmeal);
    }

    // ---------------- 校验 ----------------

    private Setmeal requireAlive(Long setmealId) {
        Setmeal setmeal = setmealId == null ? null : setmealMapper.selectById(setmealId);
        if (setmeal == null || Integer.valueOf(1).equals(setmeal.getIsDeleted())) {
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
        if (category == null || Integer.valueOf(1).equals(category.getIsDeleted())
                || !shopId.equals(category.getShopId())) {
            throw new ParamException("分类不存在或不属于本店");
        }
        if (!Integer.valueOf(2).equals(category.getType())) {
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
            if (dish == null || Integer.valueOf(1).equals(dish.getIsDeleted()) || !shopId.equals(dish.getShopId())) {
                throw new ParamException("菜品不存在或不属于本店：" + item.getDishId());
            }
        }
    }

    /** 同店套餐名唯一；修改时排除自己 */
    private void requireNameFree(Long shopId, String name, Long excludeId) {
        int count = setmealMapper.selectCount(new LambdaQueryWrapper<Setmeal>()
                .eq(Setmeal::getShopId, shopId)
                .eq(Setmeal::getName, name)
                .eq(Setmeal::getIsDeleted, 0)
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
        SetmealResponseDTO dto = new SetmealResponseDTO();
        dto.setId(setmeal.getId());
        dto.setShopId(setmeal.getShopId());
        dto.setCategoryId(setmeal.getCategoryId());
        dto.setName(setmeal.getName());
        dto.setPrice(setmeal.getPrice());
        dto.setImage(setmeal.getImage());
        dto.setDescription(setmeal.getDescription());
        dto.setStatus(setmeal.getStatus());

        List<SetmealDish> relations = setmealDishMapper.selectList(
                new LambdaQueryWrapper<SetmealDish>().eq(SetmealDish::getSetmealId, setmeal.getId())
                        .orderByAsc(SetmealDish::getSort));
        if (relations.isEmpty()) {
            dto.setDishes(new ArrayList<>());
            return dto;
        }
        // 一次批量查菜名与单价，避免 N+1
        Map<Long, Dish> dishes = dishMapper.selectBatchIds(
                        relations.stream().map(SetmealDish::getDishId).distinct().collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(Dish::getId, Function.identity(), (a, b) -> a));
        dto.setDishes(relations.stream().map(r -> {
            SetmealResponseDTO.Item item = new SetmealResponseDTO.Item();
            item.setDishId(r.getDishId());
            item.setCopies(r.getCopies());
            Dish dish = dishes.get(r.getDishId());
            if (dish != null) {
                item.setDishName(dish.getName());
                item.setDishPrice(dish.getPrice());
            }
            return item;
        }).collect(Collectors.toList()));
        return dto;
    }
}
