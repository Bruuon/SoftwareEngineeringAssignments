package elm.trade.config;

import elm.api.client.AccountClient;
import elm.api.client.CouponClient;
import elm.api.client.PointClient;
import elm.api.client.ShopClient;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@Configuration
@EnableScheduling
@EnableFeignClients(clients = {AccountClient.class, ShopClient.class, CouponClient.class, elm.api.client.WalletClient.class, PointClient.class})
public class TradeConfiguration {

    @Bean
    public Clock tradeClock() {
        return Clock.systemDefaultZone();
    }
}
