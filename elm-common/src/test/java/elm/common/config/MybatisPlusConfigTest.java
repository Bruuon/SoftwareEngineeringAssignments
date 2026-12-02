package elm.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/** 分页插件装配测试。 MyBatis-Plus 的 selectPage 不装拦截器就会静默退化成全表查询， 单元测试发现不了，只能在容器里验证 Bean 真的存在。 */
@SpringJUnitConfig(MybatisPlusConfig.class)
@DisplayName("MyBatis-Plus 插件装配")
class MybatisPlusConfigTest {

    @Autowired private MybatisPlusInterceptor interceptor;

    @Test
    @DisplayName("容器中注册了分页拦截器")
    void interceptor_containsPagination() {
        assertTrue(
                interceptor.getInterceptors().stream()
                        .anyMatch(PaginationInnerInterceptor.class::isInstance),
                "缺少 PaginationInnerInterceptor，selectPage 会退化为全表查询");
    }

    @Test
    @DisplayName("分页方言为 MySQL")
    void interceptor_usesMysqlDialect() {
        PaginationInnerInterceptor pagination =
                interceptor.getInterceptors().stream()
                        .filter(PaginationInnerInterceptor.class::isInstance)
                        .map(PaginationInnerInterceptor.class::cast)
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("缺少 PaginationInnerInterceptor"));
        assertEquals(DbType.MYSQL, pagination.getDbType());
    }
}
