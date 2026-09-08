package elm.service.impl;

import elm.entity.Shop;
import elm.service.ShopService;
import org.springframework.stereotype.Service;

/**
 * 占位实现，供 Spring 装配与 M5/M6 编译使用。
 * M2 店铺模块负责人接手后请整体替换本类。
 */
@Service
public class ShopServiceImpl implements ShopService {

    @Override
    public Shop getById(Long shopId) {
        throw new UnsupportedOperationException("待实现");
    }
}
