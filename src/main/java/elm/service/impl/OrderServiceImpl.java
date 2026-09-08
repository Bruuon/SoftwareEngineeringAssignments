package elm.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.dto.CreateOrderDTO;
import elm.dto.OrderQuery;
import elm.mapper.OrderDetailMapper;
import elm.mapper.OrderMapper;
import elm.service.AddressBookService;
import elm.service.CartService;
import elm.service.DishService;
import elm.service.OrderService;
import elm.service.SetmealService;
import elm.service.ShopService;
import elm.vo.OrderDetailVO;
import elm.vo.OrderVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 订单服务实现。红灯阶段，方法体待实现。
 */
@Service
public class OrderServiceImpl implements OrderService {

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private OrderDetailMapper orderDetailMapper;

    @Autowired
    private CartService cartService;

    @Autowired
    private ShopService shopService;

    @Autowired
    private DishService dishService;

    @Autowired
    private SetmealService setmealService;

    @Autowired
    private AddressBookService addressBookService;

    @Override
    public OrderVO create(CreateOrderDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public Page<OrderVO> pageByUser(OrderQuery query) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public OrderDetailVO getDetail(Long orderId) {
        throw new UnsupportedOperationException("待实现");
    }
}
