package elm.service.impl;

import elm.entity.Setmeal;
import elm.service.SetmealService;
import org.springframework.stereotype.Service;

/**
 * 占位实现，供 Spring 装配与 M5/M6 编译使用。
 * M4 商品模块负责人接手后请整体替换本类。
 */
@Service
public class SetmealServiceImpl implements SetmealService {

    @Override
    public Setmeal getById(Long setmealId) {
        throw new UnsupportedOperationException("待实现");
    }
}
