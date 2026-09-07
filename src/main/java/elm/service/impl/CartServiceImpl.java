package elm.service.impl;

import elm.dto.AddCartItemDTO;
import elm.entity.ShoppingCartItem;
import elm.mapper.ShoppingCartItemMapper;
import elm.service.CartService;
import elm.service.DishService;
import elm.service.SetmealService;
import elm.service.ShopService;
import elm.vo.CartItemVO;
import elm.vo.CartShopGroupVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 购物车服务实现。红灯阶段，方法体待实现。
 */
@Service
public class CartServiceImpl implements CartService {

    @Autowired
    private ShoppingCartItemMapper cartItemMapper;

    @Autowired
    private ShopService shopService;

    @Autowired
    private DishService dishService;

    @Autowired
    private SetmealService setmealService;

    @Override
    public CartItemVO addItem(AddCartItemDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public List<CartShopGroupVO> listGrouped() {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void updateQuantity(Long itemId, Integer quantity) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void removeItem(Long itemId) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public List<ShoppingCartItem> listByShop(Long shopId) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void clear(Long shopId) {
        throw new UnsupportedOperationException("待实现");
    }
}
