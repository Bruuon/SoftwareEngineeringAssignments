package elm.api.client;

import elm.api.dto.ItemPriceSnapshotDTO;
import elm.api.dto.ShopTradeSnapshotDTO;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "elm-shop-service")
public interface ShopClient {

    @GetMapping("/internal/shop/shops/{id}")
    ShopTradeSnapshotDTO shop(@PathVariable("id") Long id);

    @GetMapping("/internal/shop/items/{itemType}/{id}")
    ItemPriceSnapshotDTO item(@PathVariable("itemType") int itemType, @PathVariable("id") Long id);

    @GetMapping("/internal/shop/shops/{shopId}/ownership")
    boolean ownsShop(
            @RequestParam("merchantId") Long merchantId, @PathVariable("shopId") Long shopId);

    @GetMapping("/internal/shop/shops/{shopId}/owner")
    void assertOwnedBy(
            @PathVariable("shopId") Long shopId, @RequestParam("merchantId") Long merchantId);

    @PostMapping("/internal/shop/dishes/{dishId}/deductions")
    void deductStock(@PathVariable("dishId") Long dishId, @RequestParam("quantity") int quantity);

    @PostMapping("/internal/shop/dishes/{dishId}/restorations")
    void restoreStock(@PathVariable("dishId") Long dishId, @RequestParam("quantity") int quantity);
}
