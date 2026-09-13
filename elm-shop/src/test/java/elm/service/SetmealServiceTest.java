package elm.service;

import elm.common.exception.ParamException;
import elm.entity.Setmeal;
import elm.mapper.SetmealMapper;
import elm.service.impl.SetmealServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SetmealServiceTest {

    @Mock
    private SetmealMapper setmealMapper;

    @InjectMocks
    private SetmealServiceImpl setmealService;

    @Test
    void getById_shouldThrowParamException_whenSetmealIdIsNull() {
        ParamException exception = assertThrows(
                ParamException.class,
                () -> setmealService.getById(null)
        );

        assertEquals("套餐ID不能为空", exception.getMessage());
        verify(setmealMapper, never()).selectById(null);
    }

    @Test
    void getById_shouldReturnSetmeal_whenSetmealExists() {
        Setmeal setmeal = new Setmeal();
        setmeal.setId(1L);
        setmeal.setName("双人套餐");
        setmeal.setStatus(0);
        setmeal.setIsDeleted(0);

        when(setmealMapper.selectById(1L)).thenReturn(setmeal);

        Setmeal result = setmealService.getById(1L);

        assertSame(setmeal, result);
        assertEquals(Integer.valueOf(0), result.getStatus());
        verify(setmealMapper).selectById(1L);
    }

    @Test
    void getById_shouldReturnNull_whenSetmealDoesNotExist() {
        when(setmealMapper.selectById(1L)).thenReturn(null);

        Setmeal result = setmealService.getById(1L);

        assertNull(result);
        verify(setmealMapper).selectById(1L);
    }

    @Test
    void getById_shouldReturnNull_whenSetmealIsLogicallyDeleted() {
        Setmeal setmeal = new Setmeal();
        setmeal.setId(1L);
        setmeal.setIsDeleted(1);

        when(setmealMapper.selectById(1L)).thenReturn(setmeal);

        Setmeal result = setmealService.getById(1L);

        assertNull(result);
        verify(setmealMapper).selectById(1L);
    }
}
