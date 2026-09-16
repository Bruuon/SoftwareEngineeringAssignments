package elm.service;

import elm.common.exception.BusinessException;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.ParamException;
import elm.dto.CreateProductDTO;
import elm.dto.ProductFlavorDTO;
import elm.dto.UpdateProductDTO;
import elm.entity.Category;
import elm.entity.Dish;
import elm.mapper.CategoryMapper;
import elm.mapper.DishMapper;
import elm.service.impl.DishServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.common.PageQuery;
import elm.common.Result;
import elm.common.exception.NotFoundException;
import elm.dto.ProductResponseDTO;
import elm.entity.DishFlavor;
import elm.mapper.DishFlavorMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import elm.common.PageResult;

import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
class DishServiceTest {

    @Mock
    private DishMapper dishMapper;

    @Mock
    private DishFlavorMapper dishFlavorMapper;

    @Mock
    private CategoryMapper categoryMapper;

    @Mock
    private ShopService shopService;

    @InjectMocks
    private DishServiceImpl dishService;

    @BeforeAll
    static void initializeMyBatisPlusMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(configuration, "");

        TableInfoHelper.initTableInfo(assistant, Dish.class);
        TableInfoHelper.initTableInfo(assistant, DishFlavor.class);
        TableInfoHelper.initTableInfo(assistant, Category.class);
    }

    private Category category(Long id, Long shopId, Integer type) {
        Category category = new Category();
        category.setId(id);
        category.setShopId(shopId);
        category.setType(type);
        category.setName("热销");
        category.setIsDeleted(0);
        return category;
    }

    private Dish existingDish() {
        Dish dish = new Dish();
        dish.setId(100L);
        dish.setShopId(10L);
        dish.setCategoryId(20L);
        dish.setName("宫保鸡丁");
        dish.setPrice(new BigDecimal("28.00"));
        dish.setStock(100);
        dish.setImage("https://example.com/dish.jpg");
        dish.setDescription("经典川菜");
        dish.setStatus(1);
        dish.setIsDeleted(0);
        return dish;
    }

    private ProductFlavorDTO flavor(String name, String value) {
        ProductFlavorDTO flavor = new ProductFlavorDTO();
        flavor.setName(name);
        flavor.setValue(value);
        return flavor;
    }

    @Test
    void getById_shouldReturnDish_whenDishExists() {
        // Given
        Dish dish = new Dish();
        dish.setId(1L);
        dish.setName("宫保鸡丁");
        dish.setIsDeleted(0);

        when(dishMapper.selectById(1L)).thenReturn(dish);

        // When
        Dish result = dishService.getById(1L);

        // Then
        assertSame(dish, result);
        verify(dishMapper).selectById(1L);
    }

    @Test
    void getById_shouldReturnNull_whenDishDoesNotExist() {
        // Given
        when(dishMapper.selectById(1L)).thenReturn(null);

        // When
        Dish result = dishService.getById(1L);

        // Then
        assertNull(result);
        verify(dishMapper).selectById(1L);
    }

    @Test
    void getById_shouldReturnNull_whenDishIsLogicallyDeleted() {
        // Given
        Dish dish = new Dish();
        dish.setId(1L);
        dish.setIsDeleted(1);

        when(dishMapper.selectById(1L)).thenReturn(dish);

        // When
        Dish result = dishService.getById(1L);

        // Then
        assertNull(result);
        verify(dishMapper).selectById(1L);
    }

    @Test
    void getById_shouldThrowParamException_whenDishIdIsNull() {
        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.getById(null)
        );

        assertEquals("商品ID不能为空", exception.getMessage());
        verify(dishMapper, never()).selectById(null);
    }

    @Test
    @DisplayName("CR-9 取消订单回补库存")
    void restoreStock_addsBack() {
        when(dishMapper.restoreStock(1L, 2)).thenReturn(1);

        assertDoesNotThrow(() -> dishService.restoreStock(1L, 2));

        verify(dishMapper).restoreStock(1L, 2);
    }

    @Test
    @DisplayName("CR-9 回补库存：菜品不存在时抛业务异常")
    void restoreStock_rejectsMissingDish() {
        when(dishMapper.restoreStock(1L, 2)).thenReturn(0);

        assertThrows(BusinessException.class, () -> dishService.restoreStock(1L, 2));
    }

    @Test
    @DisplayName("CR-9 回补库存：数量必须为正")
    void restoreStock_rejectsNonPositive() {
        assertThrows(ParamException.class, () -> dishService.restoreStock(1L, 0));
        verify(dishMapper, never()).restoreStock(any(), anyInt());
    }

    @Test
    void deductStock_shouldSucceed_whenStockIsEnough() {
        // Given
        when(dishMapper.deductStock(1L, 2)).thenReturn(1);

        // When + Then
        assertDoesNotThrow(
                () -> dishService.deductStock(1L, 2)
        );

        verify(dishMapper).deductStock(1L, 2);
    }

    @Test
    void deductStock_shouldThrowBusinessException_whenUpdateFails() {
        // Given
        when(dishMapper.deductStock(1L, 2)).thenReturn(0);

        // When + Then
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> dishService.deductStock(1L, 2)
        );

        assertEquals("商品不存在或库存不足", exception.getMessage());
        verify(dishMapper).deductStock(1L, 2);
    }

    @Test
    void deductStock_shouldThrowParamException_whenDishIdIsNull() {
        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.deductStock(null, 2)
        );

        assertEquals("商品ID不能为空", exception.getMessage());
        verify(dishMapper, never()).deductStock(null, 2);
    }

    @Test
    void deductStock_shouldThrowParamException_whenQuantityIsNotPositive() {
        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.deductStock(1L, 0)
        );

        assertEquals("扣减数量必须大于0", exception.getMessage());
        verify(dishMapper, never()).deductStock(1L, 0);
    }

    @Test
    void getProduct_shouldReturnProductWithFlavors_whenProductExists() {
        Dish dish = new Dish();
        dish.setId(1L);
        dish.setShopId(10L);
        dish.setCategoryId(20L);
        dish.setName("宫保鸡丁");
        dish.setPrice(new BigDecimal("28.00"));
        dish.setStock(100);
        dish.setStatus(1);
        dish.setIsDeleted(0);

        DishFlavor flavor = new DishFlavor();
        flavor.setId(101L);
        flavor.setDishId(1L);
        flavor.setName("辣度");
        flavor.setValue("[\"不辣\",\"微辣\"]");

        when(dishMapper.selectById(1L)).thenReturn(dish);
        when(dishFlavorMapper.selectList(any()))
                .thenReturn(Collections.singletonList(flavor));

        Result<ProductResponseDTO> result =
                dishService.getProduct(1L);

        assertEquals(Integer.valueOf(1), result.getCode());
        assertEquals(Long.valueOf(1L), result.getData().getId());
        assertEquals("宫保鸡丁", result.getData().getName());
        assertEquals(new BigDecimal("28.00"), result.getData().getPrice());

        assertEquals(1, result.getData().getFlavors().size());
        assertEquals("辣度",
                result.getData().getFlavors().get(0).getName());

        verify(dishMapper).selectById(1L);
        verify(dishFlavorMapper).selectList(any());
    }

    @Test
    void getProduct_shouldThrowNotFoundException_whenProductDoesNotExist() {
        when(dishMapper.selectById(99L)).thenReturn(null);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> dishService.getProduct(99L)
        );

        assertEquals("商品不存在", exception.getMessage());
        verify(dishMapper).selectById(99L);
        verify(dishFlavorMapper, never()).selectList(any());
    }

    @Test
    void getProduct_shouldThrowParamException_whenProductIdIsNull() {
        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.getProduct(null)
        );

        assertEquals("商品ID不能为空", exception.getMessage());
        verify(dishMapper, never()).selectById(null);
    }

    @Test
    void listProducts_shouldReturnPagedProducts_whenProductsExist() {
        PageQuery pageQuery = mock(PageQuery.class);

        doNothing().when(pageQuery).normalize();
        when(pageQuery.getPage()).thenReturn(1);
        when(pageQuery.getPageSize()).thenReturn(10);

        Dish dish = new Dish();
        dish.setId(1L);
        dish.setShopId(10L);
        dish.setCategoryId(20L);
        dish.setName("宫保鸡丁");
        dish.setPrice(new BigDecimal("28.00"));
        dish.setStock(100);
        dish.setStatus(1);

        when(dishMapper.selectPage(any(), any()))
                .thenAnswer(invocation -> {
                    Page<Dish> page = invocation.getArgument(0);
                    page.setRecords(Collections.singletonList(dish));
                    page.setTotal(1);
                    return page;
                });

        Result<PageResult<ProductResponseDTO>> result =
                dishService.listProducts(10L, null, pageQuery, false);

        assertEquals(Integer.valueOf(1), result.getCode());
        assertNotNull(result.getData());
        assertEquals(1, result.getData().getRecords().size());
        assertEquals(
                "宫保鸡丁",
                result.getData().getRecords().get(0).getName()
        );
        assertEquals(Long.valueOf(1L), result.getData().getTotal());
        assertEquals(Integer.valueOf(1), result.getData().getPage());
        assertEquals(Integer.valueOf(10), result.getData().getPageSize());
        verify(pageQuery).normalize();
        verify(dishMapper).selectPage(any(), any());
    }

    @Test
    void listProducts_shouldReturnEmptyList_whenProductsDoNotExist() {
        PageQuery pageQuery = mock(PageQuery.class);

        doNothing().when(pageQuery).normalize();
        when(pageQuery.getPage()).thenReturn(1);
        when(pageQuery.getPageSize()).thenReturn(10);

        when(dishMapper.selectPage(any(), any()))
                .thenAnswer(invocation -> {
                    Page<Dish> page = invocation.getArgument(0);
                    page.setRecords(Collections.emptyList());
                    page.setTotal(0);
                    return page;
                });

        Result<PageResult<ProductResponseDTO>> result =
                dishService.listProducts(10L, 20L, pageQuery, false);

        assertNotNull(result.getData());
        assertNotNull(result.getData().getRecords());
        assertEquals(0, result.getData().getRecords().size());
        assertEquals(Long.valueOf(0L), result.getData().getTotal());
        assertEquals(Integer.valueOf(1), result.getData().getPage());
        assertEquals(Integer.valueOf(10), result.getData().getPageSize());

        verify(pageQuery).normalize();
        verify(dishMapper).selectPage(any(), any());
    }

    @Test
    void createProduct_shouldThrowParamException_whenDtoIsNull() {
        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, null)
        );

        assertEquals("商品信息不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenMerchantIdIsNull() {
        CreateProductDTO dto = validCreateProductDTO();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(null, 10L, dto)
        );

        assertEquals("商家ID不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenShopIdIsNull() {
        CreateProductDTO dto = validCreateProductDTO();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, null, dto)
        );

        assertEquals("店铺ID不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenCategoryIdIsNull() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setCategoryId(null);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品分类不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenNameIsBlank() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setName("   ");

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品名称不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenNameIsTooLong() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setName(String.join("", Collections.nCopies(101, "菜")));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品名称长度不能超过100个字符", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenPriceIsNull() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setPrice(null);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品价格不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenPriceIsNotPositive() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setPrice(BigDecimal.ZERO);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品价格必须大于0", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenStockIsNegative() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setStock(-1);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品库存不能小于0", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenStatusIsInvalid() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setStatus(2);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品状态只能为0或1", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenDescriptionIsTooLong() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setDescription(
                String.join("", Collections.nCopies(501, "菜"))
        );

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品描述长度不能超过500个字符", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenImageIsTooLong() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setImage(String.join("", Collections.nCopies(256, "a")));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品图片地址长度不能超过255个字符", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenFlavorIsNull() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setFlavors(Collections.singletonList(null));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品口味不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenFlavorNameIsBlank() {
        CreateProductDTO dto = validCreateProductDTO();

        ProductFlavorDTO flavor = new ProductFlavorDTO();
        flavor.setName("   ");
        flavor.setValue("[\"不辣\",\"微辣\"]");

        dto.setFlavors(Collections.singletonList(flavor));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("口味名称不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenFlavorNameIsTooLong() {
        CreateProductDTO dto = validCreateProductDTO();

        ProductFlavorDTO flavor = new ProductFlavorDTO();
        flavor.setName(
                String.join("", Collections.nCopies(51, "辣"))
        );
        flavor.setValue("[\"不辣\",\"微辣\"]");

        dto.setFlavors(Collections.singletonList(flavor));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("口味名称长度不能超过50个字符", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenFlavorValueIsBlank() {
        CreateProductDTO dto = validCreateProductDTO();

        ProductFlavorDTO flavor = new ProductFlavorDTO();
        flavor.setName("辣度");
        flavor.setValue("   ");

        dto.setFlavors(Collections.singletonList(flavor));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("口味选项不能为空", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowParamException_whenFlavorValueIsTooLong() {
        CreateProductDTO dto = validCreateProductDTO();

        ProductFlavorDTO flavor = new ProductFlavorDTO();
        flavor.setName("辣度");
        flavor.setValue(
                String.join("", Collections.nCopies(256, "a"))
        );

        dto.setFlavors(Collections.singletonList(flavor));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("口味选项长度不能超过255个字符", exception.getMessage());
    }

    @Test
    void createProduct_shouldInsertDishAndFlavors_whenInputIsValid() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setName("  宫保鸡丁  ");
        dto.setStock(null);
        dto.setStatus(null);

        ProductFlavorDTO flavor = flavor(
                "  辣度  ",
                " [\"不辣\",\"微辣\"] "
        );
        flavor.setId(999L);
        dto.setFlavors(Collections.singletonList(flavor));

        when(categoryMapper.selectById(20L))
                .thenReturn(category(20L, 10L, 1));
        when(dishMapper.insert(any(Dish.class)))
                .thenAnswer(invocation -> {
                    Dish dish = invocation.getArgument(0);
                    dish.setId(100L);
                    return 1;
                });
        when(dishFlavorMapper.insert(any(DishFlavor.class)))
                .thenReturn(1);

        Result<ProductResponseDTO> result =
                dishService.createProduct(1L, 10L, dto);

        assertEquals(Integer.valueOf(1), result.getCode());
        assertNotNull(result.getData());
        assertEquals(Long.valueOf(100L), result.getData().getId());
        assertEquals("宫保鸡丁", result.getData().getName());
        assertEquals(Integer.valueOf(0), result.getData().getStock());
        assertEquals(Integer.valueOf(0), result.getData().getStatus());
        assertEquals(1, result.getData().getFlavors().size());
        assertNull(result.getData().getFlavors().get(0).getId());
        assertEquals(
                "辣度",
                result.getData().getFlavors().get(0).getName()
        );

        ArgumentCaptor<Dish> dishCaptor =
                ArgumentCaptor.forClass(Dish.class);
        verify(dishMapper).insert(dishCaptor.capture());

        Dish savedDish = dishCaptor.getValue();
        assertEquals(Long.valueOf(10L), savedDish.getShopId());
        assertEquals(Long.valueOf(20L), savedDish.getCategoryId());
        assertEquals("宫保鸡丁", savedDish.getName());
        assertEquals(Integer.valueOf(0), savedDish.getStock());
        assertEquals(Integer.valueOf(0), savedDish.getStatus());
        assertEquals(Integer.valueOf(0), savedDish.getIsDeleted());

        ArgumentCaptor<DishFlavor> flavorCaptor =
                ArgumentCaptor.forClass(DishFlavor.class);
        verify(dishFlavorMapper).insert(flavorCaptor.capture());

        DishFlavor savedFlavor = flavorCaptor.getValue();
        assertEquals(Long.valueOf(100L), savedFlavor.getDishId());
        assertEquals("辣度", savedFlavor.getName());
        assertEquals("[\"不辣\",\"微辣\"]", savedFlavor.getValue());
    }

    @Test
    void createProduct_shouldThrowNotFoundException_whenShopDoesNotExist() {
        CreateProductDTO dto = validCreateProductDTO();
        doThrow(new NotFoundException("店铺不存在"))
                .when(shopService).assertOwnedBy(10L, 1L);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("店铺不存在", exception.getMessage());
        verify(categoryMapper, never()).selectById(20L);
        verify(dishMapper, never()).insert(any(Dish.class));
    }

    @Test
    void createProduct_shouldThrowForbiddenException_whenShopBelongsToOtherMerchant() {
        CreateProductDTO dto = validCreateProductDTO();
        doThrow(new ForbiddenException("无权操作该店铺"))
                .when(shopService).assertOwnedBy(10L, 1L);

        ForbiddenException exception = assertThrows(
                ForbiddenException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("无权操作该店铺", exception.getMessage());
        verify(categoryMapper, never()).selectById(20L);
        verify(dishMapper, never()).insert(any(Dish.class));
    }

    @Test
    void createProduct_shouldThrowNotFoundException_whenCategoryDoesNotExist() {
        CreateProductDTO dto = validCreateProductDTO();

        when(categoryMapper.selectById(20L)).thenReturn(null);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("分类不存在", exception.getMessage());
        verify(dishMapper, never()).insert(any(Dish.class));
    }

    @Test
    void createProduct_shouldThrowNotFoundException_whenCategoryIsDeleted() {
        CreateProductDTO dto = validCreateProductDTO();
        Category category = category(20L, 10L, 1);
        category.setIsDeleted(1);

        when(categoryMapper.selectById(20L)).thenReturn(category);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("分类不存在", exception.getMessage());
        verify(dishMapper, never()).insert(any(Dish.class));
    }

    @Test
    void createProduct_shouldThrowForbiddenException_whenCategoryBelongsToOtherShop() {
        CreateProductDTO dto = validCreateProductDTO();

        when(categoryMapper.selectById(20L))
                .thenReturn(category(20L, 99L, 1));

        ForbiddenException exception = assertThrows(
                ForbiddenException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("分类不属于当前店铺", exception.getMessage());
        verify(dishMapper, never()).insert(any(Dish.class));
    }

    @Test
    void createProduct_shouldThrowBusinessException_whenCategoryIsSetmealType() {
        CreateProductDTO dto = validCreateProductDTO();

        when(categoryMapper.selectById(20L))
                .thenReturn(category(20L, 10L, 2));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品只能选择菜品分类", exception.getMessage());
        verify(dishMapper, never()).insert(any(Dish.class));
    }

    @Test
    void createProduct_shouldThrowBusinessException_whenDishInsertFails() {
        CreateProductDTO dto = validCreateProductDTO();

        when(categoryMapper.selectById(20L))
                .thenReturn(category(20L, 10L, 1));
        when(dishMapper.insert(any(Dish.class))).thenReturn(0);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品创建失败", exception.getMessage());
        verify(dishFlavorMapper, never()).insert(any(DishFlavor.class));
    }

    @Test
    void createProduct_shouldThrowBusinessException_whenFlavorInsertFails() {
        CreateProductDTO dto = validCreateProductDTO();
        dto.setFlavors(Collections.singletonList(
                flavor("辣度", "[\"不辣\",\"微辣\"]")
        ));

        when(categoryMapper.selectById(20L))
                .thenReturn(category(20L, 10L, 1));
        when(dishMapper.insert(any(Dish.class)))
                .thenAnswer(invocation -> {
                    Dish dish = invocation.getArgument(0);
                    dish.setId(100L);
                    return 1;
                });
        when(dishFlavorMapper.insert(any(DishFlavor.class)))
                .thenReturn(0);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品口味保存失败", exception.getMessage());
    }

    @Test
    void createProduct_shouldThrowDuplicateException_whenUniqueKeyConflicts() {
        CreateProductDTO dto = validCreateProductDTO();

        when(categoryMapper.selectById(20L))
                .thenReturn(category(20L, 10L, 1));
        when(dishMapper.insert(any(Dish.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> dishService.createProduct(1L, 10L, dto)
        );

        assertEquals("商品名称或口味名称已存在", exception.getMessage());
    }

    private UpdateProductDTO validUpdateProductDTO() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setName("新名称");
        return dto;
    }

    @Test
    void updateProduct_shouldThrowParamException_whenDtoIsNull() {
        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, null)
        );

        assertEquals("商品信息不能为空", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenMerchantIdIsNull() {
        UpdateProductDTO dto = validUpdateProductDTO();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(null, 100L, dto)
        );

        assertEquals("商家ID不能为空", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenProductIdIsNull() {
        UpdateProductDTO dto = validUpdateProductDTO();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, null, dto)
        );

        assertEquals("商品ID不能为空", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenNoFieldIsProvided() {
        UpdateProductDTO dto = new UpdateProductDTO();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("至少提供一个需要修改的商品字段", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenNameIsBlank() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setName("   ");

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品名称不能为空", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenNameIsTooLong() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setName(String.join("", Collections.nCopies(101, "菜")));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品名称长度不能超过100个字符", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenPriceIsNotPositive() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setPrice(BigDecimal.ZERO);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品价格必须大于0", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenStockIsNegative() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setStock(-1);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品库存不能小于0", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenStatusIsInvalid() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setStatus(2);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品状态只能为0或1", exception.getMessage());
    }

    @Test
    void updateProduct_shouldThrowParamException_whenImageIsTooLong() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setImage(String.join("", Collections.nCopies(256, "a")));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals(
                "商品图片地址长度不能超过255个字符",
                exception.getMessage()
        );
    }

    @Test
    void updateProduct_shouldThrowParamException_whenDescriptionIsTooLong() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setDescription(
                String.join("", Collections.nCopies(501, "菜"))
        );

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals(
                "商品描述长度不能超过500个字符",
                exception.getMessage()
        );
    }

    @Test
    void updateProduct_shouldThrowParamException_whenFlavorIsInvalid() {
        UpdateProductDTO dto = new UpdateProductDTO();

        ProductFlavorDTO flavor = new ProductFlavorDTO();
        flavor.setName(" ");
        flavor.setValue("[\"不辣\",\"微辣\"]");

        dto.setFlavors(Collections.singletonList(flavor));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("口味名称不能为空", exception.getMessage());
    }

    @Test
    void updateProduct_shouldModifyFieldsAndKeepFlavors_whenFlavorsIsNull() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setName("  新名称  ");
        dto.setPrice(new BigDecimal("30.00"));

        Dish dish = existingDish();

        DishFlavor oldFlavor = new DishFlavor();
        oldFlavor.setId(1L);
        oldFlavor.setDishId(100L);
        oldFlavor.setName("辣度");
        oldFlavor.setValue("[\"不辣\",\"微辣\"]");

        when(dishMapper.selectById(100L)).thenReturn(dish);
        when(dishMapper.updateById(any(Dish.class))).thenReturn(1);
        when(dishFlavorMapper.selectList(any()))
                .thenReturn(Collections.singletonList(oldFlavor));

        Result<ProductResponseDTO> result =
                dishService.updateProduct(1L, 100L, dto);

        assertEquals(Integer.valueOf(1), result.getCode());
        assertEquals("新名称", result.getData().getName());
        assertEquals(new BigDecimal("30.00"), result.getData().getPrice());
        assertEquals(1, result.getData().getFlavors().size());
        assertEquals("辣度",
                result.getData().getFlavors().get(0).getName());

        ArgumentCaptor<Dish> dishCaptor =
                ArgumentCaptor.forClass(Dish.class);
        verify(dishMapper).updateById(dishCaptor.capture());
        assertEquals("新名称", dishCaptor.getValue().getName());
        assertEquals(new BigDecimal("30.00"),
                dishCaptor.getValue().getPrice());

        verify(dishFlavorMapper, never()).delete(any());
        verify(dishFlavorMapper, never()).insert(any(DishFlavor.class));
    }

    @Test
    void updateProduct_shouldClearFlavors_whenFlavorsIsEmptyList() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setFlavors(Collections.emptyList());

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        when(dishMapper.updateById(any(Dish.class))).thenReturn(1);

        Result<ProductResponseDTO> result =
                dishService.updateProduct(1L, 100L, dto);

        assertNotNull(result.getData().getFlavors());
        assertTrue(result.getData().getFlavors().isEmpty());
        verify(dishFlavorMapper).delete(any());
        verify(dishFlavorMapper, never()).insert(any(DishFlavor.class));
    }

    @Test
    void updateProduct_shouldReplaceFlavors_whenFlavorsAreProvided() {
        UpdateProductDTO dto = new UpdateProductDTO();
        ProductFlavorDTO flavor = flavor(
                "温度",
                "[\"常温\",\"加热\"]"
        );
        flavor.setId(999L);
        dto.setFlavors(Collections.singletonList(flavor));

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        when(dishMapper.updateById(any(Dish.class))).thenReturn(1);
        when(dishFlavorMapper.insert(any(DishFlavor.class)))
                .thenReturn(1);

        Result<ProductResponseDTO> result =
                dishService.updateProduct(1L, 100L, dto);

        assertEquals(1, result.getData().getFlavors().size());
        assertNull(result.getData().getFlavors().get(0).getId());
        assertEquals("温度",
                result.getData().getFlavors().get(0).getName());

        verify(dishFlavorMapper).delete(any());

        ArgumentCaptor<DishFlavor> flavorCaptor =
                ArgumentCaptor.forClass(DishFlavor.class);
        verify(dishFlavorMapper).insert(flavorCaptor.capture());
        assertEquals(Long.valueOf(100L), flavorCaptor.getValue().getDishId());
        assertEquals("温度", flavorCaptor.getValue().getName());
    }

    @Test
    void updateProduct_shouldThrowNotFoundException_whenProductDoesNotExist() {
        UpdateProductDTO dto = validUpdateProductDTO();
        when(dishMapper.selectById(100L)).thenReturn(null);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品不存在", exception.getMessage());
        verify(shopService, never()).assertOwnedBy(10L, 1L);
        verify(dishMapper, never()).updateById(any(Dish.class));
    }

    @Test
    void updateProduct_shouldThrowNotFoundException_whenShopDoesNotExist() {
        UpdateProductDTO dto = validUpdateProductDTO();

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        doThrow(new NotFoundException("店铺不存在"))
                .when(shopService).assertOwnedBy(10L, 1L);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("店铺不存在", exception.getMessage());
        verify(dishMapper, never()).updateById(any(Dish.class));
    }

    @Test
    void updateProduct_shouldThrowForbiddenException_whenShopBelongsToOtherMerchant() {
        UpdateProductDTO dto = validUpdateProductDTO();

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        doThrow(new ForbiddenException("无权操作该店铺"))
                .when(shopService).assertOwnedBy(10L, 1L);

        ForbiddenException exception = assertThrows(
                ForbiddenException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("无权操作该店铺", exception.getMessage());
        verify(dishMapper, never()).updateById(any(Dish.class));
    }

    @Test
    void updateProduct_shouldThrowNotFoundException_whenNewCategoryDoesNotExist() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setCategoryId(21L);

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        when(categoryMapper.selectById(21L)).thenReturn(null);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("分类不存在", exception.getMessage());
        verify(dishMapper, never()).updateById(any(Dish.class));
    }

    @Test
    void updateProduct_shouldThrowForbiddenException_whenNewCategoryBelongsToOtherShop() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setCategoryId(21L);

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        when(categoryMapper.selectById(21L))
                .thenReturn(category(21L, 99L, 1));

        ForbiddenException exception = assertThrows(
                ForbiddenException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("分类不属于当前店铺", exception.getMessage());
        verify(dishMapper, never()).updateById(any(Dish.class));
    }

    @Test
    void updateProduct_shouldThrowBusinessException_whenNewCategoryIsSetmealType() {
        UpdateProductDTO dto = new UpdateProductDTO();
        dto.setCategoryId(21L);

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        when(categoryMapper.selectById(21L))
                .thenReturn(category(21L, 10L, 2));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品只能选择菜品分类", exception.getMessage());
        verify(dishMapper, never()).updateById(any(Dish.class));
    }

    @Test
    void updateProduct_shouldThrowBusinessException_whenUpdateFails() {
        UpdateProductDTO dto = validUpdateProductDTO();

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        when(dishMapper.updateById(any(Dish.class))).thenReturn(0);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品修改失败", exception.getMessage());
        verify(dishFlavorMapper, never()).delete(any());
    }

    @Test
    void updateProduct_shouldThrowDuplicateException_whenUniqueKeyConflicts() {
        UpdateProductDTO dto = validUpdateProductDTO();

        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        when(dishMapper.updateById(any(Dish.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> dishService.updateProduct(1L, 100L, dto)
        );

        assertEquals("商品名称或口味名称已存在", exception.getMessage());
    }

    @Test
    void listProducts_shouldThrowParamException_whenShopIdIsNull() {
        PageQuery pageQuery = mock(PageQuery.class);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.listProducts(null, null, pageQuery, false)
        );

        assertEquals("店铺ID不能为空", exception.getMessage());
        verify(pageQuery, never()).normalize();
        verify(dishMapper, never()).selectPage(any(), any());
    }

    @Test
    void listProducts_shouldThrowParamException_whenPageQueryIsNull() {
        ParamException exception = assertThrows(
                ParamException.class,
                () -> dishService.listProducts(10L, null, null, false)
        );

        assertEquals("分页参数不能为空", exception.getMessage());
        verify(dishMapper, never()).selectPage(any(), any());
    }

    @Test
    void listProducts_shouldUseNormalizedPaginationValues() {
        PageQuery pageQuery = mock(PageQuery.class);

        doNothing().when(pageQuery).normalize();
        when(pageQuery.getPage()).thenReturn(2);
        when(pageQuery.getPageSize()).thenReturn(5);

        when(dishMapper.selectPage(any(), any()))
                .thenAnswer(invocation -> {
                    Page<Dish> page = invocation.getArgument(0);

                    assertEquals(2L, page.getCurrent());
                    assertEquals(5L, page.getSize());

                    page.setRecords(Collections.emptyList());
                    page.setTotal(12L);
                    return page;
                });

        Result<PageResult<ProductResponseDTO>> result =
                dishService.listProducts(10L, null, pageQuery, false);

        assertNotNull(result.getData());
        assertEquals(Long.valueOf(12L), result.getData().getTotal());
        assertEquals(Integer.valueOf(2), result.getData().getPage());
        assertEquals(Integer.valueOf(5), result.getData().getPageSize());

        verify(pageQuery).normalize();
        verify(dishMapper).selectPage(any(), any());
    }

    @Test
    void listProducts_shouldIncludeAllStatus_whenIncludeAllStatusIsTrue() {
        PageQuery pageQuery = mock(PageQuery.class);

        doNothing().when(pageQuery).normalize();
        when(pageQuery.getPage()).thenReturn(1);
        when(pageQuery.getPageSize()).thenReturn(10);

        Dish onSale = new Dish();
        onSale.setId(1L);
        onSale.setName("上架菜");
        onSale.setStatus(1);
        onSale.setIsDeleted(0);

        Dish offSale = new Dish();
        offSale.setId(2L);
        offSale.setName("下架菜");
        offSale.setStatus(0);
        offSale.setIsDeleted(0);

        when(dishMapper.selectPage(any(), any()))
                .thenAnswer(invocation -> {
                    Page<Dish> page = invocation.getArgument(0);
                    page.setRecords(Arrays.asList(onSale, offSale));
                    page.setTotal(2);
                    return page;
                });

        Result<PageResult<ProductResponseDTO>> result =
                dishService.listProducts(10L, null, pageQuery, true);

        assertEquals(2, result.getData().getRecords().size());
        assertEquals("上架菜", result.getData().getRecords().get(0).getName());
        assertEquals("下架菜", result.getData().getRecords().get(1).getName());
    }

    @Test
    void getProduct_shouldMapAllResponseFields() {
        LocalDateTime createdAt =
                LocalDateTime.of(2026, 9, 8, 10, 0);
        LocalDateTime updatedAt =
                LocalDateTime.of(2026, 9, 8, 11, 0);

        Dish dish = new Dish();
        dish.setId(1L);
        dish.setShopId(10L);
        dish.setCategoryId(20L);
        dish.setName("宫保鸡丁");
        dish.setPrice(new BigDecimal("28.00"));
        dish.setStock(100);
        dish.setImage("https://example.com/dish.jpg");
        dish.setDescription("经典川菜");
        dish.setStatus(1);
        dish.setIsDeleted(0);
        dish.setCreatedAt(createdAt);
        dish.setUpdatedAt(updatedAt);

        DishFlavor flavor = new DishFlavor();
        flavor.setId(101L);
        flavor.setDishId(1L);
        flavor.setName("辣度");
        flavor.setValue("[\"不辣\",\"微辣\"]");

        when(dishMapper.selectById(1L)).thenReturn(dish);
        when(dishFlavorMapper.selectList(any()))
                .thenReturn(Collections.singletonList(flavor));

        Result<ProductResponseDTO> result =
                dishService.getProduct(1L);

        ProductResponseDTO response = result.getData();

        assertNotNull(response);
        assertEquals(Long.valueOf(1L), response.getId());
        assertEquals(Long.valueOf(20L), response.getCategoryId());
        assertEquals("宫保鸡丁", response.getName());
        assertEquals(new BigDecimal("28.00"), response.getPrice());
        assertEquals(Integer.valueOf(100), response.getStock());
        assertEquals(
                "https://example.com/dish.jpg",
                response.getImage()
        );
        assertEquals("经典川菜", response.getDescription());
        assertEquals(Integer.valueOf(1), response.getStatus());
        assertEquals(createdAt, response.getCreatedAt());
        assertEquals(updatedAt, response.getUpdatedAt());

        assertNotNull(response.getFlavors());
        assertEquals(1, response.getFlavors().size());
        assertEquals(
                Long.valueOf(101L),
                response.getFlavors().get(0).getId()
        );
        assertEquals(
                "辣度",
                response.getFlavors().get(0).getName()
        );
        assertEquals(
                "[\"不辣\",\"微辣\"]",
                response.getFlavors().get(0).getValue()
        );
    }

    @Test
    void getProduct_shouldReturnEmptyFlavorList_whenProductHasNoFlavors() {
        Dish dish = new Dish();
        dish.setId(1L);
        dish.setShopId(10L);
        dish.setCategoryId(20L);
        dish.setName("米饭");
        dish.setPrice(new BigDecimal("2.00"));
        dish.setStock(100);
        dish.setStatus(1);
        dish.setIsDeleted(0);

        when(dishMapper.selectById(1L)).thenReturn(dish);
        when(dishFlavorMapper.selectList(any()))
                .thenReturn(Collections.emptyList());

        Result<ProductResponseDTO> result =
                dishService.getProduct(1L);

        assertNotNull(result.getData());
        assertNotNull(result.getData().getFlavors());
        assertTrue(result.getData().getFlavors().isEmpty());

        verify(dishMapper).selectById(1L);
        verify(dishFlavorMapper).selectList(any());
    }

    private CreateProductDTO validCreateProductDTO() {
        CreateProductDTO dto = new CreateProductDTO();
        dto.setCategoryId(20L);
        dto.setName("宫保鸡丁");
        dto.setPrice(new BigDecimal("28.00"));
        dto.setStock(100);
        dto.setImage("https://example.com/dish.jpg");
        dto.setDescription("经典川菜");
        dto.setStatus(1);
        dto.setFlavors(Collections.emptyList());
        return dto;
    }

        // ==================== 删除菜品 ====================

    
  @Test
void deleteProduct_shouldMarkDeleted_whenOwnerDeletes() {
    Dish dish = existingDish();
    when(dishMapper.selectById(100L)).thenReturn(dish);
    when(dishMapper.deleteById(100L)).thenReturn(1);

    dishService.deleteProduct(1L, 100L);

    verify(dishMapper).deleteById(100L);
    verify(dishMapper, never()).updateById(any());
}

    @Test
    void deleteProduct_shouldThrowParamException_whenMerchantIdIsNull() {
        assertThrows(ParamException.class,
                () -> dishService.deleteProduct(null, 100L));
        verify(dishMapper, never()).updateById(any());
    }

    @Test
    void deleteProduct_shouldThrowParamException_whenProductIdIsNull() {
        assertThrows(ParamException.class,
                () -> dishService.deleteProduct(1L, null));
        verify(dishMapper, never()).updateById(any());
    }

    @Test
    void deleteProduct_shouldThrowNotFoundException_whenProductDoesNotExist() {
        when(dishMapper.selectById(100L)).thenReturn(null);

        assertThrows(NotFoundException.class,
                () -> dishService.deleteProduct(1L, 100L));
        verify(dishMapper, never()).updateById(any());
    }

    @Test
    void deleteProduct_shouldThrowForbiddenException_whenShopBelongsToOtherMerchant() {
        when(dishMapper.selectById(100L)).thenReturn(existingDish());
        doThrow(new ForbiddenException("无权操作该店铺"))
                .when(shopService).assertOwnedBy(10L, 1L);

        assertThrows(ForbiddenException.class,
                () -> dishService.deleteProduct(1L, 100L));
        verify(dishMapper, never()).updateById(any());
    }
}