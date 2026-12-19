package elm.coupon.it;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;

import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;

import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.config.MyMetaObjectHandler;
import elm.common.config.MybatisPlusConfig;
import elm.coupon.constant.TemplateStatus;
import elm.coupon.constant.ValidMode;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.mapper.CouponLogMapper;
import elm.coupon.mapper.CouponMapper;
import elm.coupon.mapper.CouponTemplateMapper;
import elm.coupon.model.OrderSnapshot;
import elm.coupon.mq.NewUserPackListener;
import elm.coupon.port.CustomerActivityPort;
import elm.coupon.service.CouponGrantService;
import elm.coupon.service.CouponInflateService;
import elm.coupon.service.CouponQueryService;
import elm.coupon.service.CouponRecallService;
import elm.coupon.service.CouponUsageService;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.util.List;

import javax.sql.DataSource;

/** 每个用例使用真实数据库事务。交易服务只提供订单快照和顾客是否下过单。 */
@SpringJUnitConfig(CouponDatabaseFixture.DatabaseConfig.class)
abstract class CouponDatabaseFixture {

    static final long USER = 101L;
    static final long ORDER = 701L;

    @Autowired CouponMapper coupons;
    @Autowired CouponLogMapper logs;
    @Autowired CouponTemplateMapper templates;
    @Autowired CouponGrantService grants;
    @Autowired CouponUsageService usage;
    @Autowired CouponInflateService inflations;
    @Autowired CouponRecallService recall;
    @Autowired CouponQueryService queries;
    @Autowired NewUserPackListener listener;
    @Autowired CustomerActivityPort activity;
    @Autowired DataSource dataSource;

    @BeforeEach
    void prepareDatabase() {
        JdbcTemplate sql = new JdbcTemplate(dataSource);
        sql.update("DELETE FROM coupon_logs");
        sql.update("DELETE FROM coupons");
        sql.update("DELETE FROM coupon_templates");
        reset(activity);
        login(USER);
    }

    @AfterEach
    void clearIdentity() {
        UserContext.remove();
    }

    static void login(long user) {
        UserContext.setCurrentUser(new LoginUser(user, UserRole.CUSTOMER));
    }

    CouponTemplate template(int type, long faceValue, long threshold, int stock) {
        CouponTemplate result = new CouponTemplate();
        result.setName("测试红包");
        result.setType(type);
        result.setFaceValue(faceValue);
        result.setThreshold(threshold);
        result.setValidMode(ValidMode.RELATIVE);
        result.setValidHours(72);
        result.setTotalStock(stock);
        result.setRemainingStock(stock);
        result.setPerUserLimit(1);
        result.setStatus(TemplateStatus.ACTIVE);
        result.setInflatable(false);
        templates.insert(result);
        return result;
    }

    OrderSnapshot cart(long cents) {
        return new OrderSnapshot(3L, cents, List.of(new OrderSnapshot.Line(8L, cents)));
    }

    @Configuration
    @EnableTransactionManagement(proxyTargetClass = true)
    @MapperScan("elm.coupon.mapper")
    @ComponentScan({
        "elm.coupon.service",
        "elm.coupon.rule",
        "elm.coupon.inflate",
        "elm.coupon.policy",
        "elm.common.metrics"
    })
    @Import({
        MybatisPlusConfig.class,
        NewUserPackListener.class,
        elm.coupon.config.CouponRuntimeConfig.class
    })
    static class DatabaseConfig {

        @Bean
        public DataSource dataSource() {
            return new EmbeddedDatabaseBuilder()
                    .setType(EmbeddedDatabaseType.H2)
                    .generateUniqueName(true)
                    .addScript("classpath:coupon-schema.sql")
                    .build();
        }

        @Bean
        public PlatformTransactionManager transactionManager(DataSource source) {
            return new DataSourceTransactionManager(source);
        }

        @Bean
        public SqlSessionFactory sqlSessionFactory(
                DataSource source, MybatisPlusInterceptor interceptor) throws Exception {
            GlobalConfig config = new GlobalConfig();
            config.setMetaObjectHandler(new MyMetaObjectHandler());
            config.setDbConfig(new GlobalConfig.DbConfig());

            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setGlobalConfig(config);
            factory.setPlugins(interceptor);
            return factory.getObject();
        }

        @Bean
        public CustomerActivityPort customerActivity() {
            return mock(CustomerActivityPort.class);
        }

        @Bean
        public MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }
}
