package elm.trade.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * 缓存开关在本地裸跑（不带环境变量）时应与 docker-compose 的默认值一致。
 *
 * <p>目前 application.yml 的默认值是 false，而 docker-compose 注入 true，两边行为不一致；本测试先锁定“默认开启”这一目标。
 */
class CacheSwitchDefaultsTest {

    @Test
    void orderCacheSwitchesDefaultToEnabledLikeDockerCompose() throws IOException {
        assertThat(applicationDefault("elm.order-list-cache.enabled")).isEqualTo("true");
        assertThat(applicationDefault("elm.order-detail-cache.enabled")).isEqualTo("true");

        assertThat(composeDefault("TRADE_ORDER_LIST_CACHE_ENABLED")).isEqualTo("true");
        assertThat(composeDefault("TRADE_ORDER_DETAIL_CACHE_ENABLED")).isEqualTo("true");
    }

    @Test
    void merchantOrderListCacheSwitchDefaultsToEnabled() throws IOException {
        // 商家端列表缓存只在 application.yml 声明默认值；docker-compose 不注入该变量时沿用此默认。
        assertThat(applicationDefault("elm.merchant-order-list-cache.enabled")).isEqualTo("true");
    }

    @Test
    void refundListCacheSwitchDefaultsToEnabled() throws IOException {
        // 退款列表缓存同样只在 application.yml 声明默认值。
        assertThat(applicationDefault("elm.refund-list-cache.enabled")).isEqualTo("true");
    }

    private static String applicationDefault(String key) throws IOException {
        for (PropertySource<?> source :
                new YamlPropertySourceLoader()
                        .load("application.yml", new ClassPathResource("application.yml"))) {
            Object value = source.getProperty(key);
            if (value != null) {
                return declaredDefault(value.toString());
            }
        }
        throw new AssertionError("application.yml 未声明 " + key);
    }

    @SuppressWarnings("unchecked")
    private static String composeDefault(String variable) throws IOException {
        Map<String, Object> root;
        try (InputStream input = Files.newInputStream(repositoryFile("docker-compose.yml"))) {
            root = new Yaml().load(input);
        }
        Map<String, Object> services = (Map<String, Object>) root.get("services");
        Map<String, Object> service = (Map<String, Object>) services.get("elm-trade-service");
        Map<String, Object> environment = (Map<String, Object>) service.get("environment");
        Object value = environment.get(variable);
        if (value == null) {
            throw new AssertionError("docker-compose.yml 未声明 " + variable);
        }
        return declaredDefault(value.toString());
    }

    /** 从 {@code ${VAR:true}} 或 {@code ${VAR:-true}} 中取出默认值；直接写死布尔值时原样返回。 */
    private static String declaredDefault(String expression) {
        String value = expression.trim();
        if (!value.startsWith("${")) {
            return value;
        }
        int colon = value.indexOf(':');
        if (colon < 0) {
            return value;
        }
        int start = value.startsWith(":-", colon) ? colon + 2 : colon + 1;
        int end = value.endsWith("}") ? value.length() - 1 : value.length();
        return value.substring(start, end);
    }

    private static Path repositoryFile(String name) {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve(name);
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        throw new AssertionError("未找到 " + name);
    }
}
