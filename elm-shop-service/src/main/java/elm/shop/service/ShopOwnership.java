package elm.shop.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.shop.entity.Shop;
import elm.shop.mapper.ShopMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/** 以店铺和商家编号共同判断归属，店铺不存在时返回 false。 */
@Component
@RequiredArgsConstructor
public class ShopOwnership {

    private final ShopMapper shopMapper;

    public boolean ownsShop(Long merchantId, Long shopId) {
        return shopMapper.selectCount(
                        new LambdaQueryWrapper<Shop>()
                                .eq(Shop::getMerchantId, merchantId)
                                .eq(Shop::getId, shopId))
                > 0;
    }
}
