package elm.service.impl;

import elm.common.exception.ParamException;
import elm.entity.Setmeal;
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
}
