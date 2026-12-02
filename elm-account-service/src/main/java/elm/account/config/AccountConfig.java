package elm.account.config;

import elm.common.auth.JwtTokens;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;

@Configuration
@EnableScheduling
public class AccountConfig {

    @Bean
    public Clock accountClock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtTokens jwtTokens(
            @Value("${elm.auth.secret}") String secret,
            @Value("${elm.auth.ttl:PT30M}") Duration lifetime) {
        return new JwtTokens(secret, Clock.systemUTC(), lifetime);
    }
}
