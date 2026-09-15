package elm.service;

import elm.common.Result;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;
import elm.dto.UpdateCategoryDTO;

import java.util.List;

public interface CategoryService {

    Result<List<CategoryResponseDTO>> listByShopId(
            Long shopId,
            Integer type
    );

    Result<CategoryResponseDTO> create(
            Long merchantId,
            Long shopId,
            CreateCategoryDTO dto
    );

    /**
     * 商家修改分类。
     *
     * 分类必须属于该店铺，店铺必须属于该商家。
     */
    Result<CategoryResponseDTO> updateCategory(
            Long merchantId,
            Long shopId,
            Long categoryId,
            UpdateCategoryDTO dto
    );

    /**
     * 商家删除分类（逻辑删除）。
     *
     * 分类必须属于该店铺，店铺必须属于该商家。
     * 有关联菜品或套餐时拒绝删除。
     */
    void deleteCategory(Long merchantId, Long shopId, Long categoryId);
}