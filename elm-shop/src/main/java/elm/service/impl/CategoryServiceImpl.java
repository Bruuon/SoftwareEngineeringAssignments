package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.common.Result;
import elm.common.exception.BusinessException;
import elm.common.exception.DuplicateException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;
import elm.dto.UpdateCategoryDTO;
import elm.entity.Category;
import elm.entity.Dish;
import elm.entity.Setmeal;
import elm.mapper.CategoryMapper;
import elm.mapper.DishMapper;
import elm.mapper.SetmealMapper;
import elm.service.CategoryService;
import elm.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class CategoryServiceImpl implements CategoryService {

    @Autowired
    private CategoryMapper categoryMapper;

    @Autowired
    private ShopService shopService;

    @Autowired
    private DishMapper dishMapper;

    @Autowired
    private SetmealMapper setmealMapper;

    @Override
    public Result<List<CategoryResponseDTO>> listByShopId(
            Long shopId,
            Integer type) {

        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        if (type == null) {
            throw new ParamException("分类类型不能为空");
        }

        if (type != 1 && type != 2) {
            throw new ParamException("分类类型只能为1或2");
        }

        LambdaQueryWrapper<Category> queryWrapper =
                new LambdaQueryWrapper<>();

        queryWrapper.eq(Category::getShopId, shopId)
                .eq(Category::getType, type)
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId);

        List<Category> categories =
                categoryMapper.selectList(queryWrapper);

        List<CategoryResponseDTO> responseList = new ArrayList<>();

        for (Category category : categories) {
            responseList.add(toCategoryResponse(category));
        }

        return Result.success(responseList);
    }

    @Transactional
    @Override
    public Result<CategoryResponseDTO> create(
            Long merchantId,
            Long shopId,
            CreateCategoryDTO dto) {

        if (dto == null) {
            throw new ParamException("分类信息不能为空");
        }

        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        if (dto.getType() == null
                || (dto.getType() != 1 && dto.getType() != 2)) {
            throw new ParamException("分类类型只能为1或2");
        }

        if (dto.getName() == null || dto.getName().trim().isEmpty()) {
            throw new ParamException("分类名称不能为空");
        }

        if (dto.getName().trim().length() > 50) {
            throw new ParamException("分类名称长度不能超过50个字符");
        }

        if (dto.getSort() != null && dto.getSort() < 0) {
            throw new ParamException("排序值不能小于0");
        }

        shopService.assertOwnedBy(shopId, merchantId);

        Category category = new Category();
        category.setShopId(shopId);
        category.setType(dto.getType());
        category.setName(dto.getName().trim());
        category.setSort(dto.getSort() == null ? 0 : dto.getSort());
        category.setIsDeleted(0);

        try {
            int affectedRows = categoryMapper.insert(category);

            if (affectedRows != 1) {
                throw new BusinessException("分类创建失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new DuplicateException("分类名称已存在");
        }

        return Result.success(toCategoryResponse(category));
    }

    @Transactional
    @Override
    public Result<CategoryResponseDTO> updateCategory(
            Long merchantId,
            Long shopId,
            Long categoryId,
            UpdateCategoryDTO dto) {

        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        if (categoryId == null) {
            throw new ParamException("分类ID不能为空");
        }

        if (dto == null) {
            throw new ParamException("分类信息不能为空");
        }

        if (dto.getName() != null && dto.getName().trim().length() > 50) {
            throw new ParamException("分类名称长度不能超过50个字符");
        }

        if (dto.getSort() != null && dto.getSort() < 0) {
            throw new ParamException("排序值不能小于0");
        }

        // 归属校验：店铺是不是该商家的
        shopService.assertOwnedBy(shopId, merchantId);

        Category category = categoryMapper.selectById(categoryId);

        if (category == null || Integer.valueOf(1).equals(category.getIsDeleted())) {
            throw new NotFoundException("分类不存在");
        }

        // 分类必须属于该店铺
        if (!category.getShopId().equals(shopId)) {
            throw new NotFoundException("该分类不属于当前店铺");
        }

        if (dto.getName() != null && !dto.getName().trim().isEmpty()) {
            category.setName(dto.getName().trim());
        }

        if (dto.getSort() != null) {
            category.setSort(dto.getSort());
        }

        try {
            int affectedRows = categoryMapper.updateById(category);

            if (affectedRows != 1) {
                throw new BusinessException("分类修改失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new DuplicateException("分类名称已存在");
        }

        return Result.success(toCategoryResponse(category));
    }

    @Override
    public void deleteCategory(Long merchantId, Long shopId, Long categoryId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        if (categoryId == null) {
            throw new ParamException("分类ID不能为空");
        }

        // 归属校验：店铺是不是该商家的
        shopService.assertOwnedBy(shopId, merchantId);

        Category category = categoryMapper.selectById(categoryId);

        if (category == null || Integer.valueOf(1).equals(category.getIsDeleted())) {
            throw new NotFoundException("分类不存在");
        }

        // 分类必须属于该店铺
        if (!category.getShopId().equals(shopId)) {
            throw new NotFoundException("该分类不属于当前店铺");
        }

        // MyBatis-Plus 3.4.2 的 selectCount 返回 Integer
        Integer dishCount = dishMapper.selectCount(
                new LambdaQueryWrapper<Dish>().eq(Dish::getCategoryId, categoryId)
        );
        if (dishCount != null && dishCount > 0) {
            throw new BusinessException("该分类已关联菜品，无法删除");
        }

        Integer setmealCount = setmealMapper.selectCount(
                new LambdaQueryWrapper<Setmeal>().eq(Setmeal::getCategoryId, categoryId)
        );
        if (setmealCount != null && setmealCount > 0) {
            throw new BusinessException("该分类已关联套餐，无法删除");
        }

        // 逻辑删除
        categoryMapper.deleteById(categoryId);
    }

    private CategoryResponseDTO toCategoryResponse(Category category) {
        CategoryResponseDTO dto = new CategoryResponseDTO();
        dto.setId(category.getId());
        dto.setType(category.getType());
        dto.setName(category.getName());
        dto.setSort(category.getSort());
        dto.setCreatedAt(category.getCreatedAt());
        dto.setUpdatedAt(category.getUpdatedAt());

        return dto;
    }
}