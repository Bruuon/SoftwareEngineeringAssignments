package elm.service.impl;

import elm.common.Result;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;
import elm.service.CategoryService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CategoryServiceImpl implements CategoryService {

    @Override
    public Result<List<CategoryResponseDTO>> listByShopId(Long shopId) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Result<CategoryResponseDTO> create(
            Long merchantId,
            Long shopId,
            CreateCategoryDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }
}