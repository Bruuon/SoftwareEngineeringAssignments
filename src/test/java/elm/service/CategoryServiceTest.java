package elm.service;

import elm.common.exception.ParamException;
import elm.dto.CreateCategoryDTO;
import elm.entity.Shop;
import elm.service.impl.CategoryServiceImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import elm.entity.Category;
import elm.mapper.CategoryMapper;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import elm.common.Result;
import elm.common.exception.BusinessException;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.dto.CategoryResponseDTO;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @BeforeAll
    static void initializeMyBatisPlusMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(configuration, "");

        TableInfoHelper.initTableInfo(assistant, Category.class);
    }

    @Mock
    private CategoryMapper categoryMapper;

    @Mock
    private ShopService shopService;

    @InjectMocks
    private CategoryServiceImpl categoryService;

    private CreateCategoryDTO createValidDTO() {
        CreateCategoryDTO dto = new CreateCategoryDTO();
        dto.setType(1);
        dto.setName("热销");
        dto.setSort(1);
        return dto;
    }

    private Shop shopOwnedBy(Long merchantId) {
        Shop shop = new Shop();
        shop.setId(10L);
        shop.setMerchantId(merchantId);
        return shop;
    }

    @Test
    //调用新增分类方法时，如果分类类型非法，就应该抛出参数异常。
    void create_shouldThrowParamException_whenTypeIsInvalid() {
        // Given：准备被测试对象
        CategoryServiceImpl categoryService = new CategoryServiceImpl();

        Long merchantId = 1L;
        Long shopId = 10L;

        CreateCategoryDTO dto = new CreateCategoryDTO();
        dto.setType(3);
        dto.setName("热销");
        dto.setSort(1);

        // When + Then：调用新增方法，并断言应当抛出参数异常
        assertThrows(
                ParamException.class,
                () -> categoryService.create(merchantId, shopId, dto)
        );
    }

    @Test
    void create_shouldThrowParamException_whenNameIsBlank() {
        // Given
        CategoryServiceImpl categoryService = new CategoryServiceImpl();

        Long merchantId = 1L;
        Long shopId = 10L;

        CreateCategoryDTO dto = new CreateCategoryDTO();
        dto.setType(1);
        dto.setName("   ");
        dto.setSort(1);

        // When + Then
        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.create(merchantId, shopId, dto)
        );

        assertEquals("分类名称不能为空", exception.getMessage());
    }

    @Test
    void create_shouldThrowParamException_whenDtoIsNull() {
        CategoryServiceImpl categoryService = new CategoryServiceImpl();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.create(1L, 10L, null)
        );

        assertEquals("分类信息不能为空", exception.getMessage());
    }

    @Test
    void create_shouldThrowParamException_whenMerchantIdIsNull() {
        CategoryServiceImpl categoryService = new CategoryServiceImpl();
        CreateCategoryDTO dto = createValidDTO();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.create(null, 10L, dto)
        );

        assertEquals("商家ID不能为空", exception.getMessage());
    }

    @Test
    void create_shouldThrowParamException_whenShopIdIsNull() {
        CategoryServiceImpl categoryService = new CategoryServiceImpl();
        CreateCategoryDTO dto = createValidDTO();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.create(1L, null, dto)
        );

        assertEquals("店铺ID不能为空", exception.getMessage());
    }

    @Test
    void create_shouldThrowParamException_whenNameExceeds50Characters() {
        CategoryServiceImpl categoryService = new CategoryServiceImpl();
        CreateCategoryDTO dto = createValidDTO();

        dto.setName(String.join("", Collections.nCopies(51, "a")));

        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.create(1L, 10L, dto)
        );

        assertEquals("分类名称长度不能超过50个字符", exception.getMessage());
    }

    @Test
    void create_shouldThrowParamException_whenSortIsNegative() {
        CategoryServiceImpl categoryService = new CategoryServiceImpl();
        CreateCategoryDTO dto = createValidDTO();

        dto.setSort(-1);

        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.create(1L, 10L, dto)
        );

        assertEquals("排序值不能小于0", exception.getMessage());
    }

    @Test
    void create_shouldInsertCategoryAndReturnResponse_whenInputIsValid() {
        CreateCategoryDTO dto = createValidDTO();
        dto.setName("  热销  ");
        dto.setSort(null);

        when(shopService.getById(10L)).thenReturn(shopOwnedBy(1L));
        when(categoryMapper.insert(any(Category.class)))
                .thenAnswer(invocation -> {
                    Category category = invocation.getArgument(0);
                    category.setId(100L);
                    return 1;
                });

        Result<CategoryResponseDTO> result =
                categoryService.create(1L, 10L, dto);

        assertEquals(Integer.valueOf(1), result.getCode());
        assertNotNull(result.getData());
        assertEquals(Long.valueOf(100L), result.getData().getId());
        assertEquals(Integer.valueOf(1), result.getData().getType());
        assertEquals("热销", result.getData().getName());
        assertEquals(Integer.valueOf(0), result.getData().getSort());

        ArgumentCaptor<Category> categoryCaptor =
                ArgumentCaptor.forClass(Category.class);
        verify(categoryMapper).insert(categoryCaptor.capture());

        Category savedCategory = categoryCaptor.getValue();
        assertEquals(Long.valueOf(10L), savedCategory.getShopId());
        assertEquals(Integer.valueOf(1), savedCategory.getType());
        assertEquals("热销", savedCategory.getName());
        assertEquals(Integer.valueOf(0), savedCategory.getSort());
        assertEquals(Integer.valueOf(0), savedCategory.getIsDeleted());
    }

    @Test
    void create_shouldThrowNotFoundException_whenShopDoesNotExist() {
        CreateCategoryDTO dto = createValidDTO();
        when(shopService.getById(10L)).thenReturn(null);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> categoryService.create(1L, 10L, dto)
        );

        assertEquals("店铺不存在", exception.getMessage());
        verify(categoryMapper, never()).insert(any(Category.class));
    }

    @Test
    void create_shouldThrowForbiddenException_whenShopBelongsToOtherMerchant() {
        CreateCategoryDTO dto = createValidDTO();
        when(shopService.getById(10L)).thenReturn(shopOwnedBy(2L));

        ForbiddenException exception = assertThrows(
                ForbiddenException.class,
                () -> categoryService.create(1L, 10L, dto)
        );

        assertEquals("无权操作该店铺", exception.getMessage());
        verify(categoryMapper, never()).insert(any(Category.class));
    }

    @Test
    void create_shouldThrowBusinessException_whenInsertFails() {
        CreateCategoryDTO dto = createValidDTO();

        when(shopService.getById(10L)).thenReturn(shopOwnedBy(1L));
        when(categoryMapper.insert(any(Category.class))).thenReturn(0);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> categoryService.create(1L, 10L, dto)
        );

        assertEquals("分类创建失败", exception.getMessage());
    }

    @Test
    void create_shouldThrowDuplicateException_whenNameConflicts() {
        CreateCategoryDTO dto = createValidDTO();

        when(shopService.getById(10L)).thenReturn(shopOwnedBy(1L));
        when(categoryMapper.insert(any(Category.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> categoryService.create(1L, 10L, dto)
        );

        assertEquals("分类名称已存在", exception.getMessage());
    }

    @Test
    void listByShopId_shouldThrowParamException_whenShopIdIsNull() {
        CategoryServiceImpl categoryService = new CategoryServiceImpl();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.listByShopId(null, 1)
        );

        assertEquals("店铺ID不能为空", exception.getMessage());
    }

    @Test
    void listByShopId_shouldThrowParamException_whenTypeIsNull() {
        CategoryServiceImpl categoryService = new CategoryServiceImpl();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.listByShopId(10L, null)
        );

        assertEquals("分类类型不能为空", exception.getMessage());
    }

    @Test
    void listByShopId_shouldThrowParamException_whenTypeIsInvalid() {
        CategoryServiceImpl categoryService = new CategoryServiceImpl();

        ParamException exception = assertThrows(
                ParamException.class,
                () -> categoryService.listByShopId(10L, 3)
        );

        assertEquals("分类类型只能为1或2", exception.getMessage());
    }

    @Test
    void listByShopId_shouldReturnCategoryList_whenCategoriesExist() {
        // Given：准备 Mapper 将要返回的数据库实体
        Category first = new Category();
        first.setId(1L);
        first.setShopId(10L);
        first.setType(1);
        first.setName("热销");
        first.setSort(1);

        Category second = new Category();
        second.setId(2L);
        second.setShopId(10L);
        second.setType(1);
        second.setName("主食");
        second.setSort(2);

        List<Category> categories = Arrays.asList(first, second);

        when(categoryMapper.selectList(any()))
                .thenReturn(categories);

        // When：调用真实 Service
        Result<List<CategoryResponseDTO>> result =
                categoryService.listByShopId(10L, 1);

        // Then：检查返回结果
        assertEquals(Integer.valueOf(1), result.getCode());
        assertNotNull(result.getData());
        assertEquals(2, result.getData().size());

        assertEquals(Long.valueOf(1L), result.getData().get(0).getId());
        assertEquals("热销", result.getData().get(0).getName());
        assertEquals(Integer.valueOf(1), result.getData().get(0).getType());
        assertEquals(Integer.valueOf(1), result.getData().get(0).getSort());

        assertEquals(Long.valueOf(2L), result.getData().get(1).getId());
        assertEquals("主食", result.getData().get(1).getName());

        verify(categoryMapper).selectList(any());
    }

    @Test
    void listByShopId_shouldReturnEmptyList_whenCategoriesDoNotExist() {
        // Given
        when(categoryMapper.selectList(any()))
                .thenReturn(Collections.emptyList());

        // When
        Result<List<CategoryResponseDTO>> result =
                categoryService.listByShopId(10L, 1);

        // Then
        assertEquals(Integer.valueOf(1), result.getCode());
        assertNotNull(result.getData());
        assertEquals(0, result.getData().size());

        verify(categoryMapper).selectList(any());
    }
}
