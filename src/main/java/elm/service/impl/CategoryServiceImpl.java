package elm.service.impl;

import elm.common.Result;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;
import elm.service.CategoryService;
import org.springframework.stereotype.Service;
import elm.common.exception.ParamException;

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

        if (dto.getType() == null
                || (dto.getType() != 1 && dto.getType() != 2)) {
            throw new ParamException("分类类型只能为1或2");
        }

        if (dto.getName() == null || dto.getName().trim().isEmpty()) {
            throw new ParamException("分类名称不能为空");
        }

        throw new UnsupportedOperationException("待实现");
    }
}