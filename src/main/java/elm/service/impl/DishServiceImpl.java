package elm.service.impl;

import elm.entity.Dish;
import elm.service.DishService;
import org.springframework.stereotype.Service;

/**
 * 占位实现，供 Spring 装配与 M5/M6 编译使用。
 * M4 商品模块负责人接手后请整体替换本类。
 */
@Service
public class DishServiceImpl implements DishService {

    @Override
    public Dish getById(Long dishId) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void deductStock(Long dishId, int quantity) {
        throw new UnsupportedOperationException("待实现");
    }
}
