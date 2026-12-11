package elm.gateway.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ApiPathNormalizerTest {

    @ParameterizedTest
    @CsvSource({
        "/api/v1/orders/42,/api/v1/orders/{id}",
        "/api/v1/merchant/shops/7/products/19,/api/v1/merchant/shops/{id}/products/{id}",
        "/api/v1/users/9f8b7c6d-1234-4abc-9def-0123456789ab/profile,/api/v1/users/{id}/profile",
        "/api/v1/shops/3/categories/,/api/v1/shops/{id}/categories",
        "/api/v1/coupons/claims,/api/v1/coupons/claims",
        "/api/v1/addresses/42/default,/api/v1/addresses/{id}/default"
    })
    void replacesPathIdentifiersWithPlaceholder(String raw, String expected) {
        assertThat(ApiPathNormalizer.normalize(raw)).isEqualTo(expected);
    }

    @Test
    void keepsRootAndEmptyPathStable() {
        assertThat(ApiPathNormalizer.normalize("/")).isEqualTo("/");
        assertThat(ApiPathNormalizer.normalize("")).isEmpty();
        assertThat(ApiPathNormalizer.normalize(null)).isEmpty();
    }
}
