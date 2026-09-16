package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.common.BaseContext;
import elm.common.ItemType;
import elm.common.OrderStatus;
import elm.common.PageResult;
import elm.coupon.model.CouponOption;
import elm.coupon.vo.CouponOptionVO;
import elm.coupon.model.OrderSnapshot;
import elm.coupon.service.CouponUsageService;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.CreateOrderDTO;
import elm.dto.OrderQuery;
import elm.entity.AddressBook;
import elm.entity.Dish;
import elm.entity.Order;
import elm.entity.OrderDetail;
import elm.entity.Setmeal;
import elm.entity.Shop;
import elm.entity.ShoppingCartItem;
import elm.mapper.OrderDetailMapper;
import elm.mapper.OrderMapper;
import elm.service.AddressBookService;
import elm.service.CartService;
import elm.service.DishService;
import elm.service.OrderService;
import elm.service.SetmealService;
import elm.service.ShopService;
import elm.vo.OrderDetailVO;
import elm.vo.OrderItemVO;
import elm.vo.OrderVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 订单服务实现。
 *
 * 两条贯穿全类的约束：
 *
 * 一、金额全程 BigDecimal，落库前 setScale(2, HALF_UP)。任何中途转 int 的写法
 *     都会让 9.90 × 3 变成 29 元，是用户直接感知的资损。
 *
 * 二、购物车允许跨店，所以下单只结算 dto.shopId 那家店的行，也只清空那家店的车。
 *     用无条件的清空会把用户在别家店挑好的商品一起删掉。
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

    @Autowired
    private CouponUsageService couponUsageService;

    /** 红包模块降级开关。关闭后下单完全不碰红包，传了券码也忽略 */
    @Value("${elm.coupon.enabled:true}")
    private boolean couponEnabled = true;

    public void setCouponEnabled(boolean couponEnabled) {
        this.couponEnabled = couponEnabled;
    }

    /**
     * 下单。订单与明细在同一事务中落库，扣库存失败则整体回滚。
     *
     * 扣库存放在落库之前：库存不足时订单与明细都不该产生，
     * 让异常在写入任何数据之前抛出，事务回滚的范围最小。
     */
    @Override
    @Transactional
    public OrderVO create(CreateOrderDTO dto) {
        if (dto.getShopId() == null) {
            throw new ParamException("shopId 不能为空，一个订单只能属于一家店铺");
        }
        if (dto.getAddressId() == null) {
            throw new ParamException("addressId 不能为空");
        }

        // 店铺能否下单由 ShopService 统一判定，本模块不重写规则
        shopService.assertShopAvailable(dto.getShopId());
        // 地址的存在性与属主校验在 AddressBookService 内部完成，不存在 404、非本人 403
        AddressBook address = addressBookService.getById(dto.getAddressId());

        List<ShoppingCartItem> rows = cartService.listByShop(dto.getShopId());
        if (rows == null || rows.isEmpty()) {
            throw new BusinessException("该店铺的购物车为空，不能下单");
        }

        List<ResolvedLine> resolved = rows.stream().map(this::resolve).collect(Collectors.toList());
        List<OrderDetail> details = resolved.stream().map(r -> r.detail).collect(Collectors.toList());
        BigDecimal amount = details.stream()
                .map(OrderDetail::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        // 起送价与配送费来自店铺配置；没配按 0
        Shop shop = shopService.getById(dto.getShopId());
        BigDecimal minOrder = zeroIfNull(shop == null ? null : shop.getMinOrderAmount());
        BigDecimal deliveryFee = zeroIfNull(shop == null ? null : shop.getDeliveryFee());
        if (amount.compareTo(minOrder) < 0) {
            throw new BusinessException("未达起送价，还差 "
                    + minOrder.subtract(amount).setScale(2, RoundingMode.HALF_UP).toPlainString() + " 元");
        }

        // 红包：先评估，不可用就在写入任何数据之前拒绝。关闭开关时整段跳过（降级）
        OrderSnapshot snapshot = snapshotOf(dto.getShopId(), amount, resolved);
        snapshot.setDeliveryFee(toCents(deliveryFee));
        CouponOption coupon = null;
        if (couponEnabled && dto.getCouponCode() != null && !dto.getCouponCode().trim().isEmpty()) {
            coupon = couponUsageService.evaluate(dto.getCouponCode().trim(), snapshot);
        }
        BigDecimal discount = coupon == null ? BigDecimal.ZERO : toYuan(coupon.getDiscount());

        // 先扣库存：不足时在写入任何数据之前抛出
        rows.forEach(this::deductStockIfDish);

        Order order = buildOrder(dto, address, amount);
        order.setCouponCode(coupon == null ? null : coupon.getCoupon().getCode());
        order.setDiscountAmount(discount);
        order.setDeliveryFee(deliveryFee);
        // 红包只抵商品金额，配送费原样加上
        order.setPayableAmount(amount.subtract(discount).add(deliveryFee).setScale(2, RoundingMode.HALF_UP));
        orderMapper.insert(order);

        details.forEach(detail -> {
            detail.setOrderId(order.getId());
            orderDetailMapper.insert(detail);
        });

        // 订单有了 id 才核销，流水里要记它。核销内部再评估一次并走乐观锁，并发抢券只成功一次
        if (coupon != null) {
            couponUsageService.use(coupon.getCoupon().getCode(), snapshot, order.getId());
        }

        // 只清空本店的购物车，别家店的商品留在车里
        cartService.clear(dto.getShopId());

        return toOrderVO(order);
    }

    /**
     * 顾客取消订单（CR-9）。回补库存、退券、改状态在同一事务内，任一步失败整体回滚。
     * 先改状态再回补：状态更新失败（并发被商家派送）时不该有任何库存被加回去。
     */
    @Override
    @Transactional
    public void cancel(Long orderId, String reason) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new NotFoundException("订单不存在");
        }
        if (!order.getUserId().equals(BaseContext.getCurrentId())) {
            throw new ForbiddenException("无权取消他人的订单");
        }
        if (order.getStatus() == null || order.getStatus() != OrderStatus.PENDING_DISPATCH) {
            throw new BusinessException("只有待派送的订单可以取消");
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(LocalDateTime.now());
        order.setCancelReason(reason == null || reason.trim().isEmpty() ? null : reason.trim());
        if (orderMapper.updateById(order) == 0) {
            throw new BusinessException("订单状态已变化，请刷新后重试");
        }

        // 套餐下单时没扣库存，回补也只回补菜品行
        List<OrderDetail> details = orderDetailMapper.selectList(
                new LambdaQueryWrapper<OrderDetail>().eq(OrderDetail::getOrderId, orderId));
        for (OrderDetail detail : details) {
            if (ItemType.DISH == detail.getItemType()) {
                dishService.restoreStock(detail.getDishId(), detail.getQuantity());
            }
        }

        if (order.getCouponCode() != null && !order.getCouponCode().isEmpty()) {
            couponUsageService.release(order.getCouponCode(), orderId);
        }
    }

    @Override
    public PageResult<OrderVO> pageByUser(OrderQuery query) {
        // 越界参数在这里就拦掉，不落到数据库层
        query.normalize();

        Page<Order> page = new Page<>(query.getPage(), query.getPageSize());
        Page<Order> result = orderMapper.selectPage(page,
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getUserId, BaseContext.getCurrentId())
                        .eq(query.getStatus() != null, Order::getStatus, query.getStatus())
                        .eq(query.getShopId() != null, Order::getShopId, query.getShopId())
                        .orderByDesc(Order::getCreatedAt));

        List<OrderVO> records = result.getRecords() == null
                ? new ArrayList<>()
                : result.getRecords().stream().map(this::toOrderVO).collect(Collectors.toList());
        return new PageResult<>(records, result.getTotal(),
                (int) result.getCurrent(), (int) result.getSize());
    }

    @Override
    public PageResult<OrderVO> pageByShop(Long merchantId, Long shopId, OrderQuery query) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        shopService.assertOwnedBy(shopId, merchantId);

        query.normalize();

        Page<Order> page = new Page<>(query.getPage(), query.getPageSize());
        Page<Order> result = orderMapper.selectPage(page,
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getShopId, shopId)
                        .eq(query.getStatus() != null, Order::getStatus, query.getStatus())
                        .orderByDesc(Order::getCreatedAt));

        List<OrderVO> records = result.getRecords() == null
                ? new ArrayList<>()
                : result.getRecords().stream().map(this::toOrderVO).collect(Collectors.toList());
        return new PageResult<>(records, result.getTotal(),
                (int) result.getCurrent(), (int) result.getSize());
    }

    @Override
    public void dispatch(Long merchantId, Long orderId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (orderId == null) {
            throw new ParamException("订单ID不能为空");
        }

        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new NotFoundException("订单不存在");
        }

        shopService.assertOwnedBy(order.getShopId(), merchantId);

        if (order.getStatus() == null || order.getStatus() != OrderStatus.PENDING_DISPATCH) {
            throw new BusinessException("当前订单状态不是待派送，不可派送");
        }

        order.setStatus(OrderStatus.DISPATCHED);
        orderMapper.updateById(order);
    }

    @Override
    public void complete(Long merchantId, Long orderId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (orderId == null) {
            throw new ParamException("订单ID不能为空");
        }

        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new NotFoundException("订单不存在");
        }

        shopService.assertOwnedBy(order.getShopId(), merchantId);

        if (order.getStatus() == null || order.getStatus() != OrderStatus.DISPATCHED) {
            throw new BusinessException("当前订单状态不是已派送，不可完成");
        }

        order.setStatus(OrderStatus.COMPLETED);
        orderMapper.updateById(order);
    }

    @Override
    public OrderDetailVO getDetail(Long orderId) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new NotFoundException("订单不存在");
        }
        if (!order.getUserId().equals(BaseContext.getCurrentId())) {
            throw new ForbiddenException("无权查看他人的订单");
        }

        List<OrderDetail> details = orderDetailMapper.selectList(
                new LambdaQueryWrapper<OrderDetail>().eq(OrderDetail::getOrderId, orderId));

        OrderDetailVO vo = new OrderDetailVO();
        copyOrderFields(order, vo);
        vo.setDetails(details.stream().map(this::toItemVO).collect(Collectors.toList()));
        return vo;
    }

    @Override
    public List<CouponOptionVO> couponOptions(Long shopId) {
        List<ShoppingCartItem> rows = cartService.listByShop(shopId);
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        List<ResolvedLine> resolved = rows.stream().map(this::resolve).collect(Collectors.toList());
        BigDecimal amount = resolved.stream()
                .map(r -> r.detail.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        OrderSnapshot snapshot = snapshotOf(shopId, amount, resolved);
        // 下单前评估也要带配送费，否则免配送费券在下单页永远显示不可用
        Shop shop = shopService.getById(shopId);
        snapshot.setDeliveryFee(toCents(zeroIfNull(shop == null ? null : shop.getDeliveryFee())));
        return couponUsageService.listOptions(snapshot).stream()
                .map(CouponOptionVO::from)
                .collect(Collectors.toList());
    }

    // ---------------- 组装 ----------------

    /** 一行购物车解析出的明细 + 它的商品分类（红包品类规则要用） */
    private static final class ResolvedLine {
        private final OrderDetail detail;
        private final Long categoryId;

        private ResolvedLine(OrderDetail detail, Long categoryId) {
            this.detail = detail;
            this.categoryId = categoryId;
        }
    }

    /**
     * 购物车行转订单明细。名称、图片、单价全部在此刻定格成快照，
     * 商家事后改价、改名、下架都不影响已生成的订单。
     */
    private ResolvedLine resolve(ShoppingCartItem row) {
        OrderDetail detail = new OrderDetail();
        Long categoryId;
        detail.setItemType(row.getItemType());
        detail.setDishId(row.getDishId());
        detail.setSetmealId(row.getSetmealId());
        detail.setDishFlavor(row.getDishFlavor());
        detail.setQuantity(row.getQuantity());

        if (ItemType.DISH == row.getItemType()) {
            Dish dish = dishService.getById(row.getDishId());
            if (dish == null) {
                throw new NotFoundException("菜品不存在或已下架，无法下单");
            }
            detail.setItemName(dish.getName());
            detail.setItemImage(dish.getImage());
            detail.setUnitPrice(dish.getPrice());
            categoryId = dish.getCategoryId();
        } else {
            Setmeal setmeal = setmealService.getById(row.getSetmealId());
            if (setmeal == null) {
                throw new NotFoundException("套餐不存在或已下架，无法下单");
            }
            detail.setItemName(setmeal.getName());
            detail.setItemImage(setmeal.getImage());
            detail.setUnitPrice(setmeal.getPrice());
            categoryId = setmeal.getCategoryId();
        }

        detail.setAmount(detail.getUnitPrice()
                .multiply(BigDecimal.valueOf(row.getQuantity()))
                .setScale(2, RoundingMode.HALF_UP));
        return new ResolvedLine(detail, categoryId);
    }

    /** 交给红包模块的值对象：金额一律转成分 */
    private OrderSnapshot snapshotOf(Long shopId, BigDecimal amount, List<ResolvedLine> resolved) {
        List<OrderSnapshot.Line> lines = resolved.stream()
                .map(r -> new OrderSnapshot.Line(r.categoryId, toCents(r.detail.getAmount())))
                .collect(Collectors.toList());
        return new OrderSnapshot(shopId, toCents(amount), lines);
    }

    private static long toCents(BigDecimal yuan) {
        return yuan.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }

    private static BigDecimal toYuan(long cents) {
        return BigDecimal.valueOf(cents, 2);
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** 套餐表没有库存字段，阶段一套餐不扣库存 */
    private void deductStockIfDish(ShoppingCartItem row) {
        if (ItemType.DISH == row.getItemType()) {
            dishService.deductStock(row.getDishId(), row.getQuantity());
        }
    }

    private Order buildOrder(CreateOrderDTO dto, AddressBook address, BigDecimal amount) {
        Order order = new Order();
        // 订单号对外展示，与自增主键分开：主键给外键用，订单号给用户看
        order.setOrderNo(IdWorker.getIdStr());
        order.setUserId(BaseContext.getCurrentId());
        order.setShopId(dto.getShopId());
        order.setAddressBookId(dto.getAddressId());
        // 阶段一不接支付，下单直接进入待派送
        order.setStatus(OrderStatus.PENDING_DISPATCH);
        order.setAmount(amount);
        order.setRemark(dto.getRemark());
        // 地址快照：用户事后改地址簿不影响历史订单
        order.setConsignee(address.getConsignee());
        order.setPhone(address.getPhone());
        order.setRegion(address.getRegion());
        order.setAddressDetail(address.getAddressDetail());
        return order;
    }

    private OrderVO toOrderVO(Order order) {
        OrderVO vo = new OrderVO();
        copyOrderFields(order, vo);
        return vo;
    }

    private void copyOrderFields(Order order, OrderVO vo) {
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setShopId(order.getShopId());
        vo.setShopName(shopService.getShopName(order.getShopId()));
        vo.setStatus(order.getStatus());
        vo.setAmount(order.getAmount());
        vo.setCouponCode(order.getCouponCode());
        vo.setDiscountAmount(order.getDiscountAmount());
        vo.setDeliveryFee(order.getDeliveryFee());
        vo.setPayableAmount(order.getPayableAmount());
        vo.setRemark(order.getRemark());
        vo.setConsignee(order.getConsignee());
        vo.setPhone(order.getPhone());
        vo.setRegion(order.getRegion());
        vo.setAddressDetail(order.getAddressDetail());
        vo.setCreatedAt(order.getCreatedAt());
    }

    private OrderItemVO toItemVO(OrderDetail detail) {
        OrderItemVO vo = new OrderItemVO();
        vo.setId(detail.getId());
        vo.setItemType(detail.getItemType());
        vo.setDishId(detail.getDishId());
        vo.setSetmealId(detail.getSetmealId());
        vo.setItemName(detail.getItemName());
        vo.setItemImage(detail.getItemImage());
        vo.setDishFlavor(detail.getDishFlavor());
        vo.setUnitPrice(detail.getUnitPrice());
        vo.setQuantity(detail.getQuantity());
        vo.setAmount(detail.getAmount());
        return vo;
    }
}