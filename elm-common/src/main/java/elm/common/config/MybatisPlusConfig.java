package elm.common.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 插件装配。
 *
 * <p>不注册分页拦截器时 selectPage 不会报错，只是静默退化成全表查询再在内存里切片； 不注册乐观锁拦截器时带 @Version
 * 的更新会直接报错。两者单元测试都发现不了，只有真打库才暴露。
 */
@Configuration
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        // 实体上标了 @Version 就必须注册它：MyBatis-Plus 会把 version 条件写进 SQL，
        // 却要靠这个拦截器填参数，缺了它每次 updateById 都会报 MP_OPTLOCK_VERSION_ORIGINAL not found
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        return interceptor;
    }
}
