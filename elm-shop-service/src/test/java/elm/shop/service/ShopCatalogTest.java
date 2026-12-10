package elm.shop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageResult;
import elm.shop.dto.ShopListItemDTO;
import elm.shop.entity.Shop;
import elm.shop.mapper.ShopMapper;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

@ExtendWith(MockitoExtension.class)
@DisplayName("ShopCatalog 搜索与分页测试")
class ShopCatalogTest {

    @Mock private ShopMapper shopMapper;

    @InjectMocks private ShopCatalog shopCatalog;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), Shop.class);
    }

    @Test
    @DisplayName("带关键词搜索时，向查询条件添加名称/地址/简介模糊匹配并去除首尾空格")
    void listAvailableShops_withKeyword_addsLikeCondition() {
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setShopName("川味面馆");
        shop.setBusinessStatus(1);

        when(shopMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenAnswer(
                        invocation -> {
                            Page<Shop> page = invocation.getArgument(0);
                            page.setRecords(List.of(shop));
                            page.setTotal(1L);
                            return page;
                        });

        PageResult<ShopListItemDTO> result = shopCatalog.listAvailableShops(1, "  川味  ", 1, 10);

        assertEquals(1L, result.getTotal());
        assertEquals(1, result.getRecords().size());
        assertEquals("川味面馆", result.getRecords().get(0).getShopName());

        ArgumentCaptor<LambdaQueryWrapper<Shop>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(shopMapper).selectPage(any(Page.class), captor.capture());

        LambdaQueryWrapper<Shop> wrapper = captor.getValue();
        String sqlSegment = wrapper.getSqlSegment();
        assertTrue(sqlSegment.contains("LIKE"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("%川味%"));
    }

    @Test
    @DisplayName("关键词仅为空白字符时，不添加模糊搜索条件")
    void listAvailableShops_withBlankKeyword_ignoresKeyword() {
        when(shopMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class)))
                .thenAnswer(
                        invocation -> {
                            Page<Shop> page = invocation.getArgument(0);
                            page.setRecords(List.of());
                            page.setTotal(0L);
                            return page;
                        });

        PageResult<ShopListItemDTO> result = shopCatalog.listAvailableShops(null, "   ", null, null);

        assertEquals(0L, result.getTotal());
        assertEquals(1, result.getPage());
        assertEquals(10, result.getPageSize());

        ArgumentCaptor<LambdaQueryWrapper<Shop>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(shopMapper).selectPage(any(Page.class), captor.capture());

        LambdaQueryWrapper<Shop> wrapper = captor.getValue();
        String sqlSegment = wrapper.getSqlSegment();
        assertFalse(sqlSegment.contains("LIKE"));
        assertFalse(
                wrapper.getParamNameValuePairs().values().stream()
                        .anyMatch(v -> v instanceof String && ((String) v).contains("%")));
    }
}
