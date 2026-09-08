package elm.service;

import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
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

@ExtendWith(MockitoExtension.class)
class DishServiceTest {

    @Mock
    private DishMapper dishMapper;

    @InjectMocks
    private DishServiceImpl dishService;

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
}