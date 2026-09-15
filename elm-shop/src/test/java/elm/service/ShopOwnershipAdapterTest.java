package elm.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import elm.entity.Shop;
import elm.mapper.ShopMapper;
import elm.service.impl.ShopOwnershipAdapter;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("店铺归属适配器 ShopOwnershipAdapter")
class ShopOwnershipAdapterTest {

    @Mock
    private ShopMapper shopMapper;

    @InjectMocks
    private ShopOwnershipAdapter adapter;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Shop.class);
    }

    @Test
    @DisplayName("按商家 id + 店铺 id 计数，有记录即归属")
    void ownsShop_countsByMerchantAndShop() {
        when(shopMapper.selectCount(any())).thenReturn(1);

        assertTrue(adapter.ownsShop(900001L, 900002L));

        ArgumentCaptor<LambdaQueryWrapper<Shop>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(shopMapper).selectCount(captor.capture());
        String sql = captor.getValue().getTargetSql().toLowerCase();
        assertTrue(sql.contains("merchant_id = ?"));
        assertTrue(sql.contains("id = ?"));
    }

    @Test
    @DisplayName("无记录即不归属")
    void ownsShop_falseWhenNoRecord() {
        when(shopMapper.selectCount(any())).thenReturn(0);

        assertFalse(adapter.ownsShop(900001L, 900002L));
    }
}
