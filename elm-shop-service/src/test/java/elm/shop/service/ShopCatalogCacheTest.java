package elm.shop.service;

import static elm.common.ShopStatus.*;
import static elm.shop.domain.CatalogStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.shop.dto.CategoryResponseDTO;
import elm.shop.dto.CreateCategoryDTO;
import elm.shop.dto.ProductResponseDTO;
import elm.shop.dto.SetmealResponseDTO;
import elm.shop.dto.ShopListItemDTO;
import elm.shop.entity.Category;
import elm.shop.entity.Dish;
import elm.shop.entity.Setmeal;
import elm.shop.entity.SetmealDish;
import elm.shop.entity.Shop;
import elm.shop.entity.ShopAudit;
import elm.shop.mapper.CategoryMapper;
import elm.shop.mapper.DishMapper;
import elm.shop.mapper.SetmealDishMapper;
import elm.shop.mapper.SetmealMapper;
import elm.shop.mapper.ShopAuditMapper;
import elm.shop.mapper.ShopMapper;
import elm.shop.service.impl.CategoryServiceImpl;
import elm.shop.service.impl.DishServiceImpl;
import elm.shop.service.impl.SetmealServiceImpl;
import elm.shop.service.impl.ShopAuditServiceImpl;
import elm.shop.service.impl.ShopServiceImpl;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@DisplayName("店铺目录与菜单 Redis 读缓存测试")
class ShopCatalogCacheTest {

    private final Map<String, String> redisStore = new ConcurrentHashMap<>();
    private StringRedisTemplate redis;
    private ShopCatalogCache cache;

    @BeforeAll
    static void initMybatisTableInfo() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Shop.class);
        TableInfoHelper.initTableInfo(assistant, ShopAudit.class);
        TableInfoHelper.initTableInfo(assistant, Category.class);
        TableInfoHelper.initTableInfo(assistant, Dish.class);
        TableInfoHelper.initTableInfo(assistant, Setmeal.class);
        TableInfoHelper.initTableInfo(assistant, SetmealDish.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisStore.clear();
        redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        lenient().when(redis.opsForValue()).thenReturn(valueOps);

        lenient()
                .when(valueOps.get(anyString()))
                .thenAnswer(invocation -> redisStore.get(invocation.getArgument(0)));
        lenient()
                .doAnswer(
                        invocation -> {
                            redisStore.put(invocation.getArgument(0), invocation.getArgument(1));
                            return null;
                        })
                .when(valueOps)
                .set(anyString(), anyString(), any(Duration.class));
        lenient()
                .when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenAnswer(
                        invocation ->
                                redisStore.putIfAbsent(
                                                invocation.getArgument(0),
                                                invocation.getArgument(1))
                                        == null);
        lenient()
                .when(redis.delete(anyString()))
                .thenAnswer(invocation -> redisStore.remove(invocation.getArgument(0)) != null);

        var beans = new StaticListableBeanFactory();
        beans.addBean("redis", redis);
        cache = new ShopCatalogCache(beans.getBeanProvider(StringRedisTemplate.class), true);
    }

    @AfterEach
    void cleanTransactionSync() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("缓存开关关闭时直接读取数据库，不访问 Redis")
    void disabledCacheReadsDirectlyFromDatabase() {
        var beans = new StaticListableBeanFactory();
        beans.addBean("redis", redis);
        var disabled = new ShopCatalogCache(beans.getBeanProvider(StringRedisTemplate.class), false);
        var calls = new AtomicInteger();

        assertThat(disabled.readDirectory("test", new TypeReference<String>() {}, () -> "db-" + calls.incrementAndGet()))
                .isEqualTo("db-1");
        assertThat(disabled.readDirectory("test", new TypeReference<String>() {}, () -> "db-" + calls.incrementAndGet()))
                .isEqualTo("db-2");
        verify(redis, never()).opsForValue();
    }

    @Test
    @DisplayName("Redis 不可用时自动降级回源数据库，不抛异常")
    void fallsBackToDatabaseWhenRedisIsUnavailable() {
        var brokenRedis = mock(StringRedisTemplate.class);
        when(brokenRedis.opsForValue()).thenThrow(new RedisConnectionFailureException("Down"));
        var beans = new StaticListableBeanFactory();
        beans.addBean("redis", brokenRedis);
        var resilientCache =
                new ShopCatalogCache(beans.getBeanProvider(StringRedisTemplate.class), true);

        List<String> dbResult = List.of("fallback");
        assertThat(resilientCache.readCategories(1L, "1", new TypeReference<List<String>>() {}, () -> dbResult))
                .isEqualTo(dbResult);
    }

    @Test
    @DisplayName("活动事务内推迟到 afterCommit 才失效版本令牌；回滚不误删缓存")
    void defersInvalidationUntilAfterTransactionCommit() {
        cache.readDirectory("list", new TypeReference<String>() {}, () -> "v1-data");
        assertThat(redisStore).containsKey("shop:directory:v1");
        String initialVersion = redisStore.get("shop:directory:v1");

        // 模拟事务开始但回滚（未触发 afterCommit）
        TransactionSynchronizationManager.initSynchronization();
        cache.invalidateDirectoryAfterCommit();
        // 提交前版本键依然存在
        assertThat(redisStore.get("shop:directory:v1")).isEqualTo(initialVersion);
        // 回滚清理，不调用 afterCommit
        TransactionSynchronizationManager.clearSynchronization();
        assertThat(redisStore.get("shop:directory:v1")).isEqualTo(initialVersion);

        // 模拟事务正常提交
        TransactionSynchronizationManager.initSynchronization();
        cache.invalidateDirectoryAfterCommit();
        for (TransactionSynchronization sync :
                TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        TransactionSynchronizationManager.clearSynchronization();
        assertThat(redisStore).doesNotContainKey("shop:directory:v1");
    }

    @Test
    @DisplayName("顾客店铺列表、店铺详情与地图图钉命中缓存；闭店/恢复营业/审核通过后立刻刷新")
    @SuppressWarnings("unchecked")
    void cachesShopDirectoryAndInvalidatesOnShopStateChanges() {
        ShopMapper shopMapper = mock(ShopMapper.class);
        ShopAuditMapper auditMapper = mock(ShopAuditMapper.class);

        Shop shop = new Shop();
        shop.setId(900001L);
        shop.setMerchantId(10L);
        shop.setShopName("演示轻食店");
        shop.setAddress("北洋园路100号");
        shop.setAuditStatus(AUDIT_APPROVED);
        shop.setPlatformStatus(PLATFORM_ENABLED);
        shop.setBusinessStatus(BUSINESS_OPEN);
        shop.setMinOrderAmount(new BigDecimal("20.00"));
        shop.setDeliveryFee(new BigDecimal("3.00"));
        shop.setLongitude(new BigDecimal("117.310000"));
        shop.setLatitude(new BigDecimal("38.995000"));

        when(shopMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenAnswer(
                        inv -> {
                            Page<Shop> page = inv.getArgument(0);
                            page.setRecords(List.of(shop));
                            page.setTotal(1L);
                            return page;
                        });
        when(shopMapper.selectById(900001L)).thenReturn(shop);
        when(shopMapper.lockById(900001L)).thenReturn(shop);
        when(shopMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(shop));

        ShopCatalog shopCatalog = new ShopCatalog(shopMapper);
        shopCatalog.setCatalogCache(cache);
        ShopServiceImpl shopService = new ShopServiceImpl(Clock.systemUTC(), shopMapper, auditMapper);
        shopService.setCatalogCache(cache);
        ShopAuditServiceImpl auditService = new ShopAuditServiceImpl(auditMapper, shopMapper);
        auditService.setCatalogCache(cache);

        // 连续两次读取列表、详情、地图图钉：只各查一次数据库
        PageResult<ShopListItemDTO> firstList = shopCatalog.listAvailableShops(1, "轻食", 1, 10);
        PageResult<ShopListItemDTO> secondList = shopCatalog.listAvailableShops(1, "轻食", 1, 10);
        assertThat(secondList.getRecords()).hasSize(1);
        assertThat(secondList.getRecords().get(0).getShopName()).isEqualTo("演示轻食店");
        assertThat(secondList.getRecords().get(0).getMinOrderAmount())
                .isEqualByComparingTo("20.00");
        assertThat(firstList.getTotal()).isEqualTo(1L);
        verify(shopMapper, times(1)).selectPage(any(Page.class), any(LambdaQueryWrapper.class));

        ShopListItemDTO detail1 = shopCatalog.getCustomerShopDetail(900001L);
        ShopListItemDTO detail2 = shopCatalog.getCustomerShopDetail(900001L);
        assertThat(detail1.getShopName()).isEqualTo("演示轻食店");
        assertThat(detail2.getDeliveryFee()).isEqualByComparingTo("3.00");
        verify(shopMapper, times(1)).selectById(900001L);

        assertThat(shopCatalog.listMapPoints()).hasSize(1);
        assertThat(shopCatalog.listMapPoints()).hasSize(1);
        verify(shopMapper, times(1)).selectList(any(LambdaQueryWrapper.class));

        // 商家执行临时闭店 -> 失效店铺目录缓存 -> 再次查询回源拿到新状态
        shopService.closeShop(900001L, 10L);
        ShopListItemDTO afterClose = shopCatalog.getCustomerShopDetail(900001L);
        assertThat(afterClose.getBusinessStatus()).isEqualTo(BUSINESS_TEMP_CLOSED);
        verify(shopMapper, times(2)).selectById(900001L);

        // 管理员审核店铺变更申请通过 -> 同样失效店铺目录缓存
        ShopAudit pendingAudit = new ShopAudit();
        pendingAudit.setId(55L);
        pendingAudit.setShopId(900001L);
        pendingAudit.setStatus(APPROVAL_PENDING);
        pendingAudit.setNewShopName("升级轻食店");
        when(auditMapper.lockById(55L)).thenReturn(pendingAudit);

        auditService.audit(55L, AUDIT_APPROVED, null);
        ShopListItemDTO afterAudit = shopCatalog.getCustomerShopDetail(900001L);
        assertThat(afterAudit.getShopName()).isEqualTo("升级轻食店");
        verify(shopMapper, times(3)).selectById(900001L);
    }

    @Test
    @DisplayName("分类、菜品与套餐按店铺与领域细粒度缓存；商家后台绕过缓存；库存变动只失效本店菜品缓存")
    @SuppressWarnings("unchecked")
    void isolatesShopMenuDomainsAndInvalidatesPreciselyOnMutations() {
        CategoryMapper categoryMapper = mock(CategoryMapper.class);
        DishMapper dishMapper = mock(DishMapper.class);
        SetmealMapper setmealMapper = mock(SetmealMapper.class);
        SetmealDishMapper setmealDishMapper = mock(SetmealDishMapper.class);
        ProductFlavors flavors = mock(ProductFlavors.class);
        ShopService shopService = mock(ShopService.class);

        LocalDateTime now = LocalDateTime.of(2026, 12, 13, 12, 0, 0);

        Category cat1 = new Category();
        cat1.setId(101L);
        cat1.setShopId(900001L);
        cat1.setType(DISH_CATEGORY);
        cat1.setName("招牌主食");
        cat1.setSort(1);
        cat1.setCreatedAt(now);
        when(categoryMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(cat1));
        when(categoryMapper.insert(any(Category.class))).thenReturn(1);

        Dish dish = new Dish();
        dish.setId(900002L);
        dish.setShopId(900001L);
        dish.setCategoryId(101L);
        dish.setName("香煎鸡腿饭");
        dish.setPrice(new BigDecimal("22.00"));
        dish.setStock(100);
        dish.setStatus(ON_SALE);
        dish.setCreatedAt(now);
        when(dishMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenAnswer(
                        inv -> {
                            Page<Dish> p = inv.getArgument(0);
                            p.setRecords(List.of(dish));
                            p.setTotal(1L);
                            return p;
                        });
        when(dishMapper.deductStock(900002L, 1))
                .thenAnswer(
                        inv -> {
                            dish.setStock(dish.getStock() - 1);
                            return 1;
                        });
        when(dishMapper.restoreStock(900002L, 1))
                .thenAnswer(
                        inv -> {
                            dish.setStock(dish.getStock() + 1);
                            return 1;
                        });

        Setmeal setmeal = new Setmeal();
        setmeal.setId(900003L);
        setmeal.setShopId(900001L);
        setmeal.setCategoryId(102L);
        setmeal.setName("元气单人餐");
        setmeal.setPrice(new BigDecimal("25.00"));
        setmeal.setStatus(ON_SALE);
        setmeal.setDeleted(ACTIVE);
        setmeal.setCreatedAt(now);
        when(setmealMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenAnswer(
                        inv -> {
                            Page<Setmeal> p = inv.getArgument(0);
                            p.setRecords(List.of(setmeal));
                            p.setTotal(1L);
                            return p;
                        });
        when(setmealDishMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        CategoryServiceImpl categoryService =
                new CategoryServiceImpl(categoryMapper, shopService, dishMapper, setmealMapper);
        categoryService.setCatalogCache(cache);

        DishServiceImpl dishService =
                new DishServiceImpl(dishMapper, flavors, categoryMapper, shopService);
        dishService.setCatalogCache(cache);

        SetmealServiceImpl setmealService =
                new SetmealServiceImpl(
                        setmealMapper, setmealDishMapper, dishMapper, categoryMapper, shopService);
        setmealService.setCatalogCache(cache);

        // 1. 店铺 900001 与店铺 900002 的分类分别缓存
        List<CategoryResponseDTO> shop1CatsFirst = categoryService.listByShopId(900001L, 1);
        List<CategoryResponseDTO> shop1CatsSecond = categoryService.listByShopId(900001L, 1);
        List<CategoryResponseDTO> shop2CatsFirst = categoryService.listByShopId(900002L, 1);
        assertThat(shop1CatsSecond).hasSize(1);
        assertThat(shop1CatsSecond.get(0).getCreatedAt()).isEqualTo(now);
        assertThat(shop1CatsFirst.get(0).getName()).isEqualTo("招牌主食");
        assertThat(shop2CatsFirst).hasSize(1);
        verify(categoryMapper, times(2)).selectList(any(LambdaQueryWrapper.class));

        // 2. 顾客侧菜品列表与套餐列表命中缓存；商家侧 includeAllStatus=true 绕过缓存直查数据库
        PageResult<ProductResponseDTO> custProducts1 =
                dishService.listProducts(900001L, null, new PageQuery(1, 20), false);
        PageResult<ProductResponseDTO> custProducts2 =
                dishService.listProducts(900001L, null, new PageQuery(1, 20), false);
        assertThat(custProducts1.getRecords().get(0).getStock()).isEqualTo(100);
        assertThat(custProducts2.getRecords().get(0).getName()).isEqualTo("香煎鸡腿饭");
        verify(dishMapper, times(1)).selectPage(any(Page.class), any(LambdaQueryWrapper.class));

        // 商家管理页查询直达数据库
        dishService.listProducts(900001L, null, new PageQuery(1, 20), true);
        verify(dishMapper, times(2)).selectPage(any(Page.class), any(LambdaQueryWrapper.class));

        PageResult<SetmealResponseDTO> custSetmeals1 =
                setmealService.listSetmeals(900001L, false, 1, 10);
        PageResult<SetmealResponseDTO> custSetmeals2 =
                setmealService.listSetmeals(900001L, false, 1, 10);
        assertThat(custSetmeals1.getRecords()).hasSize(1);
        assertThat(custSetmeals2.getRecords().get(0).getName()).isEqualTo("元气单人餐");
        verify(setmealMapper, times(1)).selectPage(any(Page.class), any(LambdaQueryWrapper.class));

        // 3. 下单扣库存（deductStock）：通过内存已记住的 dishId->shopId 零额外 selectById 失效 900001 菜品缓存，
        //    同时不失效 900001 的分类缓存和套餐缓存！
        dishService.deductStock(900002L, 1);
        verify(dishMapper, never()).selectById(900002L);

        // 分类与套餐依然命中原缓存，不查库
        categoryService.listByShopId(900001L, 1);
        setmealService.listSetmeals(900001L, false, 1, 10);
        verify(categoryMapper, times(2)).selectList(any(LambdaQueryWrapper.class));
        verify(setmealMapper, times(1)).selectPage(any(Page.class), any(LambdaQueryWrapper.class));

        // 菜品缓存已失效，回源拿到最新库存 99
        PageResult<ProductResponseDTO> afterDeduct =
                dishService.listProducts(900001L, null, new PageQuery(1, 20), false);
        assertThat(afterDeduct.getRecords().get(0).getStock()).isEqualTo(99);
        verify(dishMapper, times(3)).selectPage(any(Page.class), any(LambdaQueryWrapper.class));

        // 4. 店铺 900001 新增分类：只失效 900001 的分类缓存，店铺 900002 的分类缓存不受影响
        CreateCategoryDTO newCat = new CreateCategoryDTO();
        newCat.setName("清爽饮品");
        newCat.setType(DISH_CATEGORY);
        newCat.setSort(2);
        categoryService.create(10L, 900001L, newCat);

        categoryService.listByShopId(900002L, 1); // 仍命中 900002 缓存
        verify(categoryMapper, times(2)).selectList(any(LambdaQueryWrapper.class));

        categoryService.listByShopId(900001L, 1); // 900001 回源刷新
        verify(categoryMapper, times(3)).selectList(any(LambdaQueryWrapper.class));
    }
}
