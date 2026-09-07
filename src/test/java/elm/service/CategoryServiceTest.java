package elm.service;

import elm.common.exception.ParamException;
import elm.dto.CreateCategoryDTO;
import elm.service.impl.CategoryServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CategoryServiceTest {

    private CreateCategoryDTO createValidDTO() {
        CreateCategoryDTO dto = new CreateCategoryDTO();
        dto.setType(1);
        dto.setName("热销");
        dto.setSort(1);
        return dto;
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
}