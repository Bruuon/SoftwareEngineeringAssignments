package elm.service;

import elm.common.exception.ParamException;
import elm.dto.CreateCategoryDTO;
import elm.service.impl.CategoryServiceImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CategoryServiceTest {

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
}