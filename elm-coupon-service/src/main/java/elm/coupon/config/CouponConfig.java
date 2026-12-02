package elm.coupon.config;

import elm.api.client.ShopClient;
import elm.api.client.TradeClient;
import elm.coupon.port.CustomerActivityPort;
import elm.coupon.port.ShopOwnershipPort;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableFeignClients(clients = {ShopClient.class, TradeClient.class})
public class CouponConfig {

    @Bean
    public ShopOwnershipPort shopOwnership(ShopClient shops) {
        return shops::ownsShop;
    }

    @Bean
    public CustomerActivityPort customerActivity(TradeClient trade) {
        return trade::hasOrders;
    }
}
