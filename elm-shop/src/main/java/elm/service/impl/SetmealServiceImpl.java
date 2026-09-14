package elm.service.impl;

import elm.common.exception.ParamException;
import elm.common.PageResult;
import elm.dto.CreateSetmealDTO;
import elm.dto.SetmealResponseDTO;
import elm.dto.UpdateSetmealDTO;
import elm.entity.Setmeal;
import elm.mapper.CategoryMapper;
import elm.mapper.DishMapper;
import elm.mapper.SetmealDishMapper;
import elm.service.ShopService;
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
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public SetmealResponseDTO getSetmeal(Long setmealId) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public SetmealResponseDTO createSetmeal(Long merchantId, Long shopId, CreateSetmealDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public SetmealResponseDTO updateSetmeal(Long merchantId, Long setmealId, UpdateSetmealDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void deleteSetmeal(Long merchantId, Long setmealId) {
        throw new UnsupportedOperationException("待实现");
    }
}
