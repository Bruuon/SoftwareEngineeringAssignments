package elm.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import elm.common.Result;
import elm.common.exception.BusinessException;
import elm.common.exception.DuplicateException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;
import elm.dto.UpdateCategoryDTO;
import elm.entity.Category;
import elm.entity.Dish;
import elm.entity.Setmeal;
import elm.mapper.CategoryMapper;
import elm.mapper.DishMapper;
import elm.mapper.SetmealMapper;
import elm.service.impl.CategoryServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @BeforeAll
    static void initializeMyBatisPlusMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(configuration, "");

        TableInfoHelper.initTableInfo(assistant, Category.class);
        TableInfoHelper.initTableInfo(assistant, Dish.class);
        TableInfoHelper.initTableInfo(assistant, Setmeal.class);
    }

    @Mock
    private CategoryMapper categoryMapper;

    @Mock
    private DishMapper dishMapper;

    @Mock
    private SetmealMapper setmealMapper;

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

    // ==================== 新增分类 ====================

    @Test
    @DisplayName("新增分类：类型非法抛 ParamException")
    void create_shouldThrowParamException_whenTypeIsInvalid() {
        CreateCategoryDTO dto = new CreateCategoryDTO();
        dto.setType(3);
        dto.setName("热销");
        dto.setSort(1);

        assertThrows(ParamException.class,
                () -> categoryService.create(1L, 10L, dto));
    }

    @Test
    @DisplayName("新增分类：名称为空抛 ParamException")
    void create_shouldThrowParamException_whenNameIsBlank() {
        CreateCategoryDTO dto = new CreateCategoryDTO();
        dto.setType(1);
        dto.setName("   ");
        dto.setSort(1);

        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.create(1L, 10L, dto));
        assertEquals("分类名称不能为空", exception.getMessage());
    }

    @Test
    @DisplayName("新增分类：DTO 为空抛 ParamException")
    void create_shouldThrowParamException_whenDtoIsNull() {
        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.create(1L, 10L, null));
        assertEquals("分类信息不能为空", exception.getMessage());
    }

    @Test
    @DisplayName("新增分类：商家ID为空抛 ParamException")
    void create_shouldThrowParamException_whenMerchantIdIsNull() {
        CreateCategoryDTO dto = createValidDTO();

        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.create(null, 10L, dto));
        assertEquals("商家ID不能为空", exception.getMessage());
    }

    @Test
    @DisplayName("新增分类：店铺ID为空抛 ParamException")
    void create_shouldThrowParamException_whenShopIdIsNull() {
        CreateCategoryDTO dto = createValidDTO();

        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.create(1L, null, dto));
        assertEquals("店铺ID不能为空", exception.getMessage());
    }

    @Test
    @DisplayName("新增分类：名称超过50字符抛 ParamException")
    void create_shouldThrowParamException_whenNameExceeds50Characters() {
        CreateCategoryDTO dto = createValidDTO();
        dto.setName(String.join("", Collections.nCopies(51, "a")));

        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.create(1L, 10L, dto));
        assertEquals("分类名称长度不能超过50个字符", exception.getMessage());
    }

    @Test
    @DisplayName("新增分类：排序值为负数抛 ParamException")
    void create_shouldThrowParamException_whenSortIsNegative() {
        CreateCategoryDTO dto = createValidDTO();
        dto.setSort(-1);

        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.create(1L, 10L, dto));
        assertEquals("排序值不能小于0", exception.getMessage());
    }

    @Test
    @DisplayName("新增分类成功")
    void create_shouldInsertCategoryAndReturnResponse_whenInputIsValid() {
        CreateCategoryDTO dto = createValidDTO();
        dto.setName("  热销  ");
        dto.setSort(null);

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
        verify(shopService).assertOwnedBy(10L, 1L);
        assertEquals(Long.valueOf(10L), savedCategory.getShopId());
        assertEquals(Integer.valueOf(1), savedCategory.getType());
        assertEquals("热销", savedCategory.getName());
        assertEquals(Integer.valueOf(0), savedCategory.getSort());
        assertEquals(Integer.valueOf(0), savedCategory.getIsDeleted());
    }

    @Test
    @DisplayName("新增分类：店铺不存在抛 NotFoundException")
    void create_shouldThrowNotFoundException_whenShopDoesNotExist() {
        CreateCategoryDTO dto = createValidDTO();
        doThrow(new NotFoundException("店铺不存在"))
                .when(shopService).assertOwnedBy(10L, 1L);

        NotFoundException exception = assertThrows(NotFoundException.class,
                () -> categoryService.create(1L, 10L, dto));
        assertEquals("店铺不存在", exception.getMessage());
        verify(categoryMapper, never()).insert(any(Category.class));
    }

    @Test
    @DisplayName("新增分类：越权抛 ForbiddenException")
    void create_shouldThrowForbiddenException_whenShopBelongsToOtherMerchant() {
        CreateCategoryDTO dto = createValidDTO();
        doThrow(new ForbiddenException("无权操作该店铺"))
                .when(shopService).assertOwnedBy(10L, 1L);

        ForbiddenException exception = assertThrows(ForbiddenException.class,
                () -> categoryService.create(1L, 10L, dto));
        assertEquals("无权操作该店铺", exception.getMessage());
        verify(categoryMapper, never()).insert(any(Category.class));
    }

    @Test
    @DisplayName("新增分类：插入失败抛 BusinessException")
    void create_shouldThrowBusinessException_whenInsertFails() {
        CreateCategoryDTO dto = createValidDTO();
        when(categoryMapper.insert(any(Category.class))).thenReturn(0);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> categoryService.create(1L, 10L, dto));
        assertEquals("分类创建失败", exception.getMessage());
    }

    @Test
    @DisplayName("新增分类：名称冲突抛 DuplicateException")
    void create_shouldThrowDuplicateException_whenNameConflicts() {
        CreateCategoryDTO dto = createValidDTO();
        when(categoryMapper.insert(any(Category.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        DuplicateException exception = assertThrows(DuplicateException.class,
                () -> categoryService.create(1L, 10L, dto));
        assertEquals("分类名称已存在", exception.getMessage());
    }

    // ==================== 查询分类 ====================

    @Test
    @DisplayName("查询分类：店铺ID为空抛 ParamException")
    void listByShopId_shouldThrowParamException_whenShopIdIsNull() {
        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.listByShopId(null, 1));
        assertEquals("店铺ID不能为空", exception.getMessage());
    }

    @Test
    @DisplayName("查询分类：类型为空抛 ParamException")
    void listByShopId_shouldThrowParamException_whenTypeIsNull() {
        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.listByShopId(10L, null));
        assertEquals("分类类型不能为空", exception.getMessage());
    }

    @Test
    @DisplayName("查询分类：类型非法抛 ParamException")
    void listByShopId_shouldThrowParamException_whenTypeIsInvalid() {
        ParamException exception = assertThrows(ParamException.class,
                () -> categoryService.listByShopId(10L, 3));
        assertEquals("分类类型只能为1或2", exception.getMessage());
    }

    @Test
    @DisplayName("查询分类：有数据返回列表")
    void listByShopId_shouldReturnCategoryList_whenCategoriesExist() {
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

        when(categoryMapper.selectList(any())).thenReturn(categories);

        Result<List<CategoryResponseDTO>> result =
                categoryService.listByShopId(10L, 1);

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
    @DisplayName("查询分类：无数据返回空列表")
    void listByShopId_shouldReturnEmptyList_whenCategoriesDoNotExist() {
        when(categoryMapper.selectList(any())).thenReturn(Collections.emptyList());

        Result<List<CategoryResponseDTO>> result =
                categoryService.listByShopId(10L, 1);

        assertEquals(Integer.valueOf(1), result.getCode());
        assertNotNull(result.getData());
        assertEquals(0, result.getData().size());

        verify(categoryMapper).selectList(any());
    }

    // ==================== 修改分类 ====================

    @Test
    @DisplayName("修改分类成功")
    void updateCategory_success() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(10L);
        category.setType(1);
        category.setName("旧名称");
        category.setSort(1);
        category.setIsDeleted(0);

        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");
        dto.setSort(2);

        when(categoryMapper.selectById(1L)).thenReturn(category);
        when(categoryMapper.updateById(any(Category.class))).thenReturn(1);

        Result<CategoryResponseDTO> result =
                categoryService.updateCategory(1L, 10L, 1L, dto);

        assertEquals(Integer.valueOf(1), result.getCode());
        assertNotNull(result.getData());
        assertEquals("新名称", result.getData().getName());
        assertEquals(Integer.valueOf(2), result.getData().getSort());

        verify(shopService).assertOwnedBy(10L, 1L);
        verify(categoryMapper).updateById(any(Category.class));
    }

    @Test
    @DisplayName("修改分类：商家ID为空抛 ParamException")
    void updateCategory_nullMerchantId_throwsParamException() {
        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");

        assertThrows(ParamException.class,
                () -> categoryService.updateCategory(null, 10L, 1L, dto));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：店铺ID为空抛 ParamException")
    void updateCategory_nullShopId_throwsParamException() {
        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");

        assertThrows(ParamException.class,
                () -> categoryService.updateCategory(1L, null, 1L, dto));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：分类ID为空抛 ParamException")
    void updateCategory_nullCategoryId_throwsParamException() {
        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");

        assertThrows(ParamException.class,
                () -> categoryService.updateCategory(1L, 10L, null, dto));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：DTO 为空抛 ParamException")
    void updateCategory_nullDto_throwsParamException() {
        assertThrows(ParamException.class,
                () -> categoryService.updateCategory(1L, 10L, 1L, null));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：名称超过50字符抛 ParamException")
    void updateCategory_nameTooLong_throwsParamException() {
        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName(String.join("", Collections.nCopies(51, "a")));

        assertThrows(ParamException.class,
                () -> categoryService.updateCategory(1L, 10L, 1L, dto));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：排序值为负数抛 ParamException")
    void updateCategory_negativeSort_throwsParamException() {
        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setSort(-1);

        assertThrows(ParamException.class,
                () -> categoryService.updateCategory(1L, 10L, 1L, dto));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：越权抛 ForbiddenException")
    void updateCategory_notOwned_throwsForbiddenException() {
        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");

        doThrow(new ForbiddenException("无权操作该店铺"))
                .when(shopService).assertOwnedBy(10L, 1L);

        assertThrows(ForbiddenException.class,
                () -> categoryService.updateCategory(1L, 10L, 1L, dto));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：分类不存在抛 NotFoundException")
    void updateCategory_notFound_throwsNotFoundException() {
        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");

        when(categoryMapper.selectById(1L)).thenReturn(null);

        assertThrows(NotFoundException.class,
                () -> categoryService.updateCategory(1L, 10L, 1L, dto));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：分类不属于当前店铺抛 NotFoundException")
    void updateCategory_categoryNotBelongToShop_throwsNotFoundException() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(99L);  // 属于另一个店铺
        category.setIsDeleted(0);

        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");

        when(categoryMapper.selectById(1L)).thenReturn(category);

        assertThrows(NotFoundException.class,
                () -> categoryService.updateCategory(1L, 10L, 1L, dto));
        verify(categoryMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改分类：名称传 null 不更新名称")
    void updateCategory_nullName_doesNotUpdateName() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(10L);
        category.setName("旧名称");
        category.setSort(1);
        category.setIsDeleted(0);

        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setSort(2);

        when(categoryMapper.selectById(1L)).thenReturn(category);
        when(categoryMapper.updateById(any(Category.class))).thenReturn(1);

        Result<CategoryResponseDTO> result =
                categoryService.updateCategory(1L, 10L, 1L, dto);

        assertEquals("旧名称", result.getData().getName());
        assertEquals(Integer.valueOf(2), result.getData().getSort());
    }

    @Test
    @DisplayName("修改分类：更新失败抛 BusinessException")
    void updateCategory_updateFails_throwsBusinessException() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(10L);
        category.setIsDeleted(0);

        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");

        when(categoryMapper.selectById(1L)).thenReturn(category);
        when(categoryMapper.updateById(any(Category.class))).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> categoryService.updateCategory(1L, 10L, 1L, dto));
        assertEquals("分类修改失败", ex.getMessage());
    }

    @Test
    @DisplayName("修改分类：名称冲突抛 DuplicateException")
    void updateCategory_nameConflicts_throwsDuplicateException() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(10L);
        category.setIsDeleted(0);

        UpdateCategoryDTO dto = new UpdateCategoryDTO();
        dto.setName("新名称");

        when(categoryMapper.selectById(1L)).thenReturn(category);
        when(categoryMapper.updateById(any(Category.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        DuplicateException ex = assertThrows(DuplicateException.class,
                () -> categoryService.updateCategory(1L, 10L, 1L, dto));
        assertEquals("分类名称已存在", ex.getMessage());
    }

    // ==================== 删除分类 ====================

    @Test
    @DisplayName("删除分类成功")
    void deleteCategory_success() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(10L);
        category.setType(1);
        category.setIsDeleted(0);

        when(categoryMapper.selectById(1L)).thenReturn(category);
        when(dishMapper.selectCount(any())).thenReturn(0);
        when(setmealMapper.selectCount(any())).thenReturn(0);
        when(categoryMapper.deleteById(1L)).thenReturn(1);

        categoryService.deleteCategory(1L, 10L, 1L);

        verify(shopService).assertOwnedBy(10L, 1L);
        verify(categoryMapper).deleteById(1L);
    }

    @Test
    @DisplayName("删除分类：商家ID为空抛 ParamException")
    void deleteCategory_nullMerchantId_throwsParamException() {
        assertThrows(ParamException.class,
                () -> categoryService.deleteCategory(null, 10L, 1L));
        verify(categoryMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除分类：店铺ID为空抛 ParamException")
    void deleteCategory_nullShopId_throwsParamException() {
        assertThrows(ParamException.class,
                () -> categoryService.deleteCategory(1L, null, 1L));
        verify(categoryMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除分类：分类ID为空抛 ParamException")
    void deleteCategory_nullCategoryId_throwsParamException() {
        assertThrows(ParamException.class,
                () -> categoryService.deleteCategory(1L, 10L, null));
        verify(categoryMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除分类：越权抛 ForbiddenException")
    void deleteCategory_notOwned_throwsForbiddenException() {
        doThrow(new ForbiddenException("无权操作该店铺"))
                .when(shopService).assertOwnedBy(10L, 1L);

        assertThrows(ForbiddenException.class,
                () -> categoryService.deleteCategory(1L, 10L, 1L));
        verify(categoryMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除分类：分类不存在抛 NotFoundException")
    void deleteCategory_notFound_throwsNotFoundException() {
        when(categoryMapper.selectById(1L)).thenReturn(null);

        assertThrows(NotFoundException.class,
                () -> categoryService.deleteCategory(1L, 10L, 1L));
        verify(categoryMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除分类：分类已逻辑删除抛 NotFoundException")
    void deleteCategory_logicallyDeleted_throwsNotFoundException() {
        Category category = new Category();
        category.setId(1L);
        category.setIsDeleted(1);

        when(categoryMapper.selectById(1L)).thenReturn(category);

        assertThrows(NotFoundException.class,
                () -> categoryService.deleteCategory(1L, 10L, 1L));
        verify(categoryMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除分类：分类不属于当前店铺抛 NotFoundException")
    void deleteCategory_categoryNotBelongToShop_throwsNotFoundException() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(99L);
        category.setIsDeleted(0);

        when(categoryMapper.selectById(1L)).thenReturn(category);

        assertThrows(NotFoundException.class,
                () -> categoryService.deleteCategory(1L, 10L, 1L));
        verify(categoryMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除分类：已关联菜品抛 BusinessException")
    void deleteCategory_hasDishes_throwsBusinessException() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(10L);
        category.setIsDeleted(0);

        when(categoryMapper.selectById(1L)).thenReturn(category);
        when(dishMapper.selectCount(any())).thenReturn(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> categoryService.deleteCategory(1L, 10L, 1L));
        assertEquals("该分类已关联菜品，无法删除", ex.getMessage());
        verify(categoryMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除分类：已关联套餐抛 BusinessException")
    void deleteCategory_hasSetmeals_throwsBusinessException() {
        Category category = new Category();
        category.setId(1L);
        category.setShopId(10L);
        category.setIsDeleted(0);

        when(categoryMapper.selectById(1L)).thenReturn(category);
        when(dishMapper.selectCount(any())).thenReturn(0);
        when(setmealMapper.selectCount(any())).thenReturn(2);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> categoryService.deleteCategory(1L, 10L, 1L));
        assertEquals("该分类已关联套餐，无法删除", ex.getMessage());
        verify(categoryMapper, never()).deleteById(any());
    }
}