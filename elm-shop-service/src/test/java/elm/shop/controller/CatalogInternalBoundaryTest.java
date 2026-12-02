package elm.shop.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import elm.common.*;
import elm.common.exception.ParamException;
import elm.shop.entity.Setmeal;
import elm.shop.service.*;

import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

class CatalogInternalBoundaryTest {

    @Test
    void resolvesSetmealAndHandlesMissingOrInvalidItems() {
        var dishes = mock(DishService.class);
        var sets = mock(SetmealService.class);
        var shops = mock(ShopService.class);
        var ownership = mock(ShopOwnership.class);
        var api = new ShopInternalController(shops, dishes, sets, ownership);
        Setmeal meal = new Setmeal();
        meal.setName("午餐");
        when(sets.getById(4L)).thenReturn(meal);
        assertThat(api.item(ItemType.SETMEAL, 4L).getName()).isEqualTo("午餐");
        assertThat(api.item(ItemType.DISH, 4L)).isNull();
        assertThatThrownBy(() -> api.item(-1, 4L)).isInstanceOf(ParamException.class);
        when(ownership.ownsShop(1L, 2L)).thenReturn(true);
        assertThat(api.ownsShop(1L, 2L)).isTrue();
        api.assertOwnedBy(2L, 1L);
        verify(shops).assertOwnedBy(2L, 1L);
        api.deductStock(4L, 1);
        verify(dishes).deductStock(4L, 1);
        api.restoreStock(4L, 2);
        verify(dishes).restoreStock(4L, 2);
    }

    @Test
    void unreadableUploadReturnsParameterError() throws Exception {
        var file = mock(MultipartFile.class);
        when(file.getInputStream()).thenThrow(new IOException("read failed"));
        UserContext.setCurrentUser(new LoginUser(3L, UserRole.MERCHANT));
        try {
            var api = new FileController(mock(ImageStorageService.class));
            assertThatThrownBy(() -> api.uploadImage(file)).isInstanceOf(ParamException.class);
        } finally {
            UserContext.remove();
        }
    }
}
