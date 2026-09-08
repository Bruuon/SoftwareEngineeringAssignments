package elm.service;

import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.dto.CreateProductDTO;
import elm.dto.ProductFlavorDTO;
import elm.dto.UpdateProductDTO;
import elm.entity.Dish;
import elm.mapper.DishMapper;
import elm.service.impl.DishServiceImpl;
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

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import elm.common.PageResult;

@ExtendWith(MockitoExtension.class)
class DishServiceTest {

    @Mock
    private DishMapper dishMapper;

    @Mock
    private DishFlavorMapper dishFlavorMapper;

    @InjectMocks
    private DishServiceImpl dishService;

    @BeforeAll
    static void initializeMyBatisPlusMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(configuration, "");

        TableInfoHelper.initTableInfo(assistant, Dish.class);
        TableInfoHelper.initTableInfo(assistant, DishFlavor.class);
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
                dishService.listProducts(10L, null, pageQuery);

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
                dishService.listProducts(10L, 20L, pageQuery);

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
}