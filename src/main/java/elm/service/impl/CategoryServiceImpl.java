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

        throw new UnsupportedOperationException("待实现");
    }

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

        throw new UnsupportedOperationException("待实现");
    }
}