package elm.shop;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.util.UUID;
import java.util.function.Supplier;

@SpringBootApplication(scanBasePackages = {"elm.shop", "elm.common", "elm.api.config"})
public class ShopApplication {

    @Bean
    Clock shopClock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    Supplier<UUID> imageIds() {
        return UUID::randomUUID;
    }

    public static void main(String[] args) {
        SpringApplication.run(ShopApplication.class, args);
    }
}
