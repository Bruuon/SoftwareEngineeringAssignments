package elm.shop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageResult;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.shop.dto.CreateSetmealDTO;
import elm.shop.dto.SetmealDishDTO;
import elm.shop.dto.SetmealResponseDTO;
import elm.shop.dto.UpdateSetmealDTO;
import elm.shop.entity.Category;
import elm.shop.entity.Dish;
import elm.shop.entity.Setmeal;
import elm.shop.entity.SetmealDish;
import elm.shop.mapper.CategoryMapper;
import elm.shop.mapper.DishMapper;
import elm.shop.mapper.SetmealDishMapper;
import elm.shop.mapper.SetmealMapper;
import elm.shop.service.impl.SetmealServiceImpl;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

/**
 * 套餐管理（商家 CRUD + 列表/详情）。getById 那几条在 SetmealServiceTest，这里不重复。
 * 属主校验走 ShopService.assertOwnedBy，本类只 mock 它抛不抛。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("套餐管理 SetmealService")
class SetmealManageServiceTest {

    private static final long MERCHANT = 5L;
    private static final long OTHER_MERCHANT = 6L;
    private static final long SHOP = 7L;
    private static final long CATEGORY = 9L;
    private static final long DISH_A = 100L;
    private static final long DISH_B = 101L;
    private static final long SETMEAL = 200L;

    @Mock private SetmealMapper setmealMapper;

    @Mock private SetmealDishMapper setmealDishMapper;

    @Mock private DishMapper dishMapper;

    @Mock private CategoryMapper categoryMapper;

    @Mock private ShopService shopService;

    @InjectMocks private SetmealServiceImpl setmealService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Setmeal.class);
        TableInfoHelper.initTableInfo(assistant, SetmealDish.class);
        TableInfoHelper.initTableInfo(assistant, Dish.class);
    }

    @BeforeEach
    void setUp() {
        when(categoryMapper.selectById(CATEGORY)).thenReturn(category(CATEGORY, SHOP, 2));
        when(dishMapper.selectById(DISH_A)).thenReturn(dish(DISH_A, SHOP, "宫保鸡丁", "9.90"));
        when(dishMapper.selectById(DISH_B)).thenReturn(dish(DISH_B, SHOP, "米饭", "2.00"));
        when(dishMapper.selectBatchIds(any()))
                .thenReturn(
                        Arrays.asList(
                                dish(DISH_A, SHOP, "宫保鸡丁", "9.90"),
                                dish(DISH_B, SHOP, "米饭", "2.00")));
        when(setmealMapper.selectCount(any())).thenReturn(0);
        when(setmealMapper.selectById(SETMEAL)).thenReturn(setmeal(SETMEAL, SHOP, 0));
        when(setmealMapper.insert(any()))
                .thenAnswer(
                        inv -> {
                            inv.getArgument(0, Setmeal.class).setId(SETMEAL);
                            return 1;
                        });
        when(setmealDishMapper.selectList(any()))
                .thenReturn(Arrays.asList(setmealDish(DISH_A, 1), setmealDish(DISH_B, 2)));
        doThrow(new ForbiddenException("无权操作该店铺"))
                .when(shopService)
                .assertOwnedBy(anyLong(), eq(OTHER_MERCHANT));
    }

    // ---------------- 新建 ----------------

    @Test
    @DisplayName("新建套餐：本体落库、每道菜一行关系，初始下架")
    void create_savesSetmealAndDishes() {
        SetmealResponseDTO result = setmealService.createSetmeal(MERCHANT, SHOP, createDTO());

        ArgumentCaptor<Setmeal> captor = ArgumentCaptor.forClass(Setmeal.class);
        verify(setmealMapper).insert(captor.capture());
        assertEquals(SHOP, captor.getValue().getShopId());
        assertEquals("双人餐", captor.getValue().getName());
        assertEquals(0, captor.getValue().getStatus(), "新建默认下架，商家确认后再上架");
        assertEquals(0, captor.getValue().getDeleted());
        verify(setmealDishMapper, times(2)).insert(any(SetmealDish.class));
        assertEquals(SETMEAL, result.getId());
        assertEquals(2, result.getDishes().size());
    }

    @Test
    @DisplayName("关系行带上套餐 id、菜品 id 与份数")
    void create_writesDishRelations() {
        setmealService.createSetmeal(MERCHANT, SHOP, createDTO());

        ArgumentCaptor<SetmealDish> captor = ArgumentCaptor.forClass(SetmealDish.class);
        verify(setmealDishMapper, times(2)).insert(captor.capture());
        SetmealDish first = captor.getAllValues().get(0);
        assertEquals(SETMEAL, first.getSetmealId());
        assertEquals(DISH_A, first.getDishId());
        assertEquals(1, first.getCopies());
    }

    @Test
    @DisplayName("非本店商家不能新建，且不落库")
    void create_rejectsUnownedShop() {
        assertThrows(
                ForbiddenException.class,
                () -> setmealService.createSetmeal(OTHER_MERCHANT, SHOP, createDTO()));
        verify(setmealMapper, never()).insert(any());
    }

    @Test
    @DisplayName("名称为空 / 价格非正 / 没有菜品 / 份数非正 都拒绝")
    void create_rejectsInvalidInput() {
        CreateSetmealDTO noName = createDTO();
        noName.setName(" ");
        assertThrows(
                ParamException.class, () -> setmealService.createSetmeal(MERCHANT, SHOP, noName));

        CreateSetmealDTO badPrice = createDTO();
        badPrice.setPrice(BigDecimal.ZERO);
        assertThrows(
                ParamException.class, () -> setmealService.createSetmeal(MERCHANT, SHOP, badPrice));

        CreateSetmealDTO noDishes = createDTO();
        noDishes.setDishes(Collections.emptyList());
        assertThrows(
                ParamException.class, () -> setmealService.createSetmeal(MERCHANT, SHOP, noDishes));

        CreateSetmealDTO badCopies = createDTO();
        badCopies.getDishes().get(0).setCopies(0);
        assertThrows(
                ParamException.class,
                () -> setmealService.createSetmeal(MERCHANT, SHOP, badCopies));

        verify(setmealMapper, never()).insert(any());
    }

    @Test
    @DisplayName("同店套餐名重复返回 409")
    void create_rejectsDuplicateName() {
        when(setmealMapper.selectCount(any())).thenReturn(1);

        assertThrows(
                DuplicateException.class,
                () -> setmealService.createSetmeal(MERCHANT, SHOP, createDTO()));
        verify(setmealMapper, never()).insert(any());
    }

    @Test
    @DisplayName("分类必须是本店的套餐分类")
    void create_rejectsWrongCategory() {
        when(categoryMapper.selectById(CATEGORY)).thenReturn(category(CATEGORY, 99L, 2));
        assertThrows(
                ParamException.class,
                () -> setmealService.createSetmeal(MERCHANT, SHOP, createDTO()),
                "别家店的分类");

        when(categoryMapper.selectById(CATEGORY)).thenReturn(category(CATEGORY, SHOP, 1));
        assertThrows(
                ParamException.class,
                () -> setmealService.createSetmeal(MERCHANT, SHOP, createDTO()),
                "菜品分类不能放套餐");

        verify(setmealMapper, never()).insert(any());
    }

    @Test
    @DisplayName("菜品必须是本店的且未删除")
    void create_rejectsDishOfOtherShop() {
        when(dishMapper.selectById(DISH_B)).thenReturn(dish(DISH_B, 99L, "别家的", "1.00"));

        assertThrows(
                ParamException.class,
                () -> setmealService.createSetmeal(MERCHANT, SHOP, createDTO()));
        verify(setmealMapper, never()).insert(any());
    }

    // ---------------- 修改 ----------------

    @Test
    @DisplayName("修改字段：只改传了的，没传的保持原值")
    void update_appliesOnlyProvidedFields() {
        UpdateSetmealDTO dto = new UpdateSetmealDTO();
        dto.setPrice(new BigDecimal("45.00"));

        setmealService.updateSetmeal(MERCHANT, SETMEAL, dto);

        ArgumentCaptor<Setmeal> captor = ArgumentCaptor.forClass(Setmeal.class);
        verify(setmealMapper).updateById(captor.capture());
        assertEquals(0, new BigDecimal("45.00").compareTo(captor.getValue().getPrice()));
        assertEquals("双人餐", captor.getValue().getName(), "没传的字段不动");
    }

    @Test
    @DisplayName("传了 dishes 就整体替换：先删旧关系再插新关系")
    void update_replacesDishesWhenProvided() {
        UpdateSetmealDTO dto = new UpdateSetmealDTO();
        SetmealDishDTO only = new SetmealDishDTO();
        only.setDishId(DISH_A);
        only.setCopies(3);
        dto.setDishes(Collections.singletonList(only));

        setmealService.updateSetmeal(MERCHANT, SETMEAL, dto);

        verify(setmealDishMapper).delete(any());
        verify(setmealDishMapper, times(1)).insert(any(SetmealDish.class));
    }

    @Test
    @DisplayName("没传 dishes 时不动关系表")
    void update_keepsDishesWhenAbsent() {
        UpdateSetmealDTO dto = new UpdateSetmealDTO();
        dto.setName("三人餐");

        setmealService.updateSetmeal(MERCHANT, SETMEAL, dto);

        verify(setmealDishMapper, never()).delete(any());
        verify(setmealDishMapper, never()).insert(any());
    }

    @Test
    @DisplayName("上下架走同一个修改接口")
    void update_togglesStatus() {
        UpdateSetmealDTO dto = new UpdateSetmealDTO();
        dto.setStatus(1);

        setmealService.updateSetmeal(MERCHANT, SETMEAL, dto);

        ArgumentCaptor<Setmeal> captor = ArgumentCaptor.forClass(Setmeal.class);
        verify(setmealMapper).updateById(captor.capture());
        assertEquals(1, captor.getValue().getStatus());
    }

    @Test
    @DisplayName("改名撞到同店其他套餐返回 409")
    void update_rejectsDuplicateName() {
        when(setmealMapper.selectCount(any())).thenReturn(1);
        UpdateSetmealDTO dto = new UpdateSetmealDTO();
        dto.setName("已有的名字");

        assertThrows(
                DuplicateException.class,
                () -> setmealService.updateSetmeal(MERCHANT, SETMEAL, dto));
    }

    @Test
    @DisplayName("修改不存在或非本店的套餐分别 404 / 403")
    void update_rejectsMissingOrUnowned() {
        when(setmealMapper.selectById(999L)).thenReturn(null);
        assertThrows(
                NotFoundException.class,
                () -> setmealService.updateSetmeal(MERCHANT, 999L, new UpdateSetmealDTO()));

        assertThrows(
                ForbiddenException.class,
                () ->
                        setmealService.updateSetmeal(
                                OTHER_MERCHANT, SETMEAL, new UpdateSetmealDTO()));
        verify(setmealMapper, never()).updateById(any());
    }

    // ---------------- 删除 ----------------

    @Test
    @DisplayName("删除是逻辑删除，行还在但 is_deleted = 1")
    void delete_marksLogicallyDeleted() {
        setmealService.deleteSetmeal(MERCHANT, SETMEAL);

        // @TableLogic 将 deleteById 生成为更新 is_deleted 的 SQL。
        verify(setmealMapper).deleteById(SETMEAL);
        verify(setmealMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("非本店商家不能删")
    void delete_rejectsUnowned() {
        assertThrows(
                ForbiddenException.class,
                () -> setmealService.deleteSetmeal(OTHER_MERCHANT, SETMEAL));
        verify(setmealMapper, never()).updateById(any());
    }

    // ---------------- 列表 / 详情 ----------------

    @Test
    @DisplayName("顾客列表只查上架且未删除的")
    void list_customerSeesOnlyOnSale() {
        givenPage();

        setmealService.listSetmeals(SHOP, false, 1, 10);

        String sql = capturedPageSql();
        assertTrue(sql.contains("shop_id"));
        assertTrue(sql.contains("status"), "顾客只看上架");
    }

    @Test
    @DisplayName("商家列表看本店全部，不按状态过滤")
    void list_merchantSeesAll() {
        givenPage();

        setmealService.listSetmeals(SHOP, true, 1, 10);

        assertFalse(capturedPageSql().contains("status"));
    }

    @Test
    @DisplayName("分页参数缺省时补 1 / 10")
    void list_appliesPagingDefaults() {
        givenPage();

        PageResult<SetmealResponseDTO> result =
                setmealService.listSetmeals(SHOP, false, null, null);

        assertEquals(1, result.getPage());
        assertEquals(10, result.getPageSize());
    }

    @Test
    @DisplayName("详情带菜品名与单价，前端不用再查菜品")
    void getSetmeal_includesDishes() {
        SetmealResponseDTO dto = setmealService.getSetmeal(SETMEAL);

        assertEquals(2, dto.getDishes().size());
        assertEquals("宫保鸡丁", dto.getDishes().get(0).getDishName());
        assertEquals(0, new BigDecimal("9.90").compareTo(dto.getDishes().get(0).getDishPrice()));
        assertEquals(1, dto.getDishes().get(0).getCopies());
    }

    @Test
    @DisplayName("已删除的套餐详情 404")
    void getSetmeal_rejectsDeleted() {
        Setmeal deleted = setmeal(SETMEAL, SHOP, 1);
        deleted.setDeleted(1);
        when(setmealMapper.selectById(SETMEAL)).thenReturn(deleted);

        assertThrows(NotFoundException.class, () -> setmealService.getSetmeal(SETMEAL));
    }

    // ---------------- 夹具 ----------------

    private CreateSetmealDTO createDTO() {
        CreateSetmealDTO dto = new CreateSetmealDTO();
        dto.setCategoryId(CATEGORY);
        dto.setName("双人餐");
        dto.setPrice(new BigDecimal("39.00"));
        SetmealDishDTO a = new SetmealDishDTO();
        a.setDishId(DISH_A);
        a.setCopies(1);
        SetmealDishDTO b = new SetmealDishDTO();
        b.setDishId(DISH_B);
        b.setCopies(2);
        dto.setDishes(Arrays.asList(a, b));
        return dto;
    }

    private static Category category(long id, long shopId, int type) {
        Category c = new Category();
        c.setId(id);
        c.setShopId(shopId);
        c.setType(type);
        c.setName("套餐");
        c.setDeleted(0);
        return c;
    }

    private static Dish dish(long id, long shopId, String name, String price) {
        Dish d = new Dish();
        d.setId(id);
        d.setShopId(shopId);
        d.setName(name);
        d.setPrice(new BigDecimal(price));
        d.setStatus(1);
        d.setDeleted(0);
        return d;
    }

    private static Setmeal setmeal(long id, long shopId, int status) {
        Setmeal s = new Setmeal();
        s.setId(id);
        s.setShopId(shopId);
        s.setCategoryId(CATEGORY);
        s.setName("双人餐");
        s.setPrice(new BigDecimal("39.00"));
        s.setStatus(status);
        s.setDeleted(0);
        return s;
    }

    private static SetmealDish setmealDish(long dishId, int copies) {
        SetmealDish sd = new SetmealDish();
        sd.setSetmealId(SETMEAL);
        sd.setDishId(dishId);
        sd.setCopies(copies);
        return sd;
    }

    private void givenPage() {
        when(setmealMapper.selectPage(any(), any()))
                .thenAnswer(
                        inv -> {
                            Page<Setmeal> p = inv.getArgument(0);
                            p.setRecords(Collections.emptyList());
                            return p;
                        });
    }

    @SuppressWarnings("unchecked")
    private String capturedPageSql() {
        ArgumentCaptor<LambdaQueryWrapper<Setmeal>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(setmealMapper).selectPage(any(), captor.capture());
        return captor.getValue().getTargetSql();
    }
}
