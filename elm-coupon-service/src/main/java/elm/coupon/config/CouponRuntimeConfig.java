package elm.coupon.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.SecureRandom;
import java.time.Clock;

@Configuration
public class CouponRuntimeConfig {

    @Bean
    public Clock couponClock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    public SecureRandom couponCodeRandom() {
        return new SecureRandom();
    }
}
