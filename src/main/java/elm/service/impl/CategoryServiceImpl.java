package elm.service.impl;

import elm.common.Result;
import elm.common.exception.BusinessException;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;
import elm.entity.Shop;
import elm.service.CategoryService;
import elm.service.ShopService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import elm.common.exception.ParamException;

import java.util.List;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.entity.Category;
import elm.mapper.CategoryMapper;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;

@Service
public class CategoryServiceImpl implements CategoryService {

    @Autowired
    private CategoryMapper categoryMapper;

    @Autowired
    private ShopService shopService;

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

        Shop shop = shopService.getById(shopId);

        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (!merchantId.equals(shop.getMerchantId())) {
            throw new ForbiddenException("无权操作该店铺");
        }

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
