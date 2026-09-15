package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import elm.coupon.port.ShopOwnershipPort;
import elm.entity.Shop;
import elm.mapper.ShopMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 店铺模块回答红包模块的问题："这家店是这个商家的吗" */
@Component
public class ShopOwnershipAdapter implements ShopOwnershipPort {

    @Autowired
    private ShopMapper shopMapper;

    @Override
    public boolean ownsShop(Long merchantId, Long shopId) {
        return shopMapper.selectCount(new LambdaQueryWrapper<Shop>()
                .eq(Shop::getMerchantId, merchantId)
                .eq(Shop::getId, shopId)) > 0;
    }
}
