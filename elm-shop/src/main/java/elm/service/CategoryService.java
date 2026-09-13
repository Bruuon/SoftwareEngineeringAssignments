package elm.service;

import elm.common.Result;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;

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
}