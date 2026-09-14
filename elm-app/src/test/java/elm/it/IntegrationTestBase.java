package elm.it;

import elm.common.LoginUser;
import elm.common.ShopStatus;
import elm.common.UserRole;
import elm.entity.AddressBook;
import elm.entity.Category;
import elm.entity.Dish;
import elm.entity.Merchant;
import elm.entity.Shop;
import elm.entity.User;
import elm.coupon.constant.TemplateStatus;
import elm.coupon.constant.ValidMode;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.filter.LoginCheckFilter;
import elm.mapper.AddressBookMapper;
import elm.mapper.CategoryMapper;
import elm.mapper.DishMapper;
import elm.mapper.MerchantMapper;
import elm.mapper.ShopMapper;
import elm.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * 集成测试基类：完整容器 + 真实 MySQL + 过滤器链全开。
 *
 * 每个用例跑在一个事务里，结束后自动回滚，测试库始终干净。
 * MockMvc 请求与测试方法同线程，过滤器、Controller、Service、Mapper 都在同一事务内。
 *
 * 夹具直接走 Mapper 落库而不是走接口：集成测试要验证的是被测链路本身，
 * 前置数据的准备不该再经过一遍被测代码。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTestBase {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected UserMapper userMapper;

    @Autowired
    protected MerchantMapper merchantMapper;

    @Autowired
    protected ShopMapper shopMapper;

    @Autowired
    protected CategoryMapper categoryMapper;

    @Autowired
    protected DishMapper dishMapper;

    @Autowired
    protected AddressBookMapper addressBookMapper;

    @Autowired
    protected CouponTemplateMapper couponTemplateMapper;

    protected User newUser(String phone) {
        User user = new User();
        user.setPhone(phone);
        user.setPassword("not-used-in-it");
        user.setNickname("测试用户" + phone.substring(7));
        user.setStatus(1);
        userMapper.insert(user);
        return user;
    }

    protected Merchant newMerchant(String phone) {
        Merchant merchant = new Merchant();
        merchant.setPhone(phone);
        merchant.setPassword("not-used-in-it");
        merchant.setMerchantName("测试商家" + phone.substring(7));
        merchant.setContactName("联系人");
        merchant.setAuditStatus(1);
        merchant.setAccountStatus(1);
        merchantMapper.insert(merchant);
        return merchant;
    }

    /** 审核通过、平台启用、营业中的店铺 */
    protected Shop newOpenShop(Merchant merchant, String name) {
        Shop shop = new Shop();
        shop.setMerchantId(merchant.getId());
        shop.setShopName(name);
        shop.setAddress("测试地址");
        shop.setPhone("0571-00000000");
        shop.setAuditStatus(ShopStatus.AUDIT_APPROVED);
        shop.setBusinessStatus(ShopStatus.BUSINESS_OPEN);
        shop.setPlatformStatus(ShopStatus.PLATFORM_ENABLED);
        shopMapper.insert(shop);
        return shop;
    }

    protected Category newCategory(Shop shop) {
        Category category = new Category();
        category.setShopId(shop.getId());
        category.setType(1);
        category.setName("热菜");
        category.setSort(0);
        category.setIsDeleted(0);
        categoryMapper.insert(category);
        return category;
    }

    /** 上架、有库存的菜品 */
    protected Dish newDish(Shop shop, Category category, String name, String price, int stock) {
        Dish dish = new Dish();
        dish.setShopId(shop.getId());
        dish.setCategoryId(category.getId());
        dish.setName(name);
        dish.setPrice(new BigDecimal(price));
        dish.setStock(stock);
        dish.setStatus(1);
        dish.setIsDeleted(0);
        dishMapper.insert(dish);
        return dish;
    }

    protected AddressBook newAddress(User user) {
        AddressBook address = new AddressBook();
        address.setUserId(user.getId());
        address.setConsignee("张三");
        address.setPhone("13800138000");
        address.setRegion("浙江省杭州市西湖区");
        address.setAddressDetail("文一西路 100 号");
        address.setIsDefault(1);
        addressBookMapper.insert(address);
        return address;
    }

    /** 生效中的红包模板：领取后 72 小时有效。金额单位为分 */
    protected CouponTemplate newActiveTemplate(String name, int type, long faceCents, long thresholdCents,
                                               int stock, int perUserLimit) {
        CouponTemplate t = new CouponTemplate();
        t.setName(name);
        t.setType(type);
        t.setFaceValue(faceCents);
        t.setThreshold(thresholdCents);
        t.setValidMode(ValidMode.RELATIVE);
        t.setValidHours(72);
        t.setTotalStock(stock);
        t.setRemainingStock(stock);
        t.setPerUserLimit(perUserLimit);
        t.setStatus(TemplateStatus.ACTIVE);
        t.setInflatable(false);
        couponTemplateMapper.insert(t);
        return t;
    }

    /** 已登录的 Session，过滤器据此放行并写入 BaseContext */
    protected MockHttpSession sessionOf(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoginCheckFilter.SESSION_KEY, new LoginUser(user.getId(), UserRole.CUSTOMER));
        return session;
    }
}
