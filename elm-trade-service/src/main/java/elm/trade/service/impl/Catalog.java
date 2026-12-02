package elm.trade.service.impl;

import elm.api.client.ShopClient;
import elm.api.dto.ItemPriceSnapshotDTO;
import elm.api.dto.ShopTradeSnapshotDTO;
import elm.common.ItemType;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.trade.entity.ShoppingCartItem;

import java.util.Objects;

final class Catalog {

    private Catalog() {}

    static ShopTradeSnapshotDTO requireAvailable(ShopTradeSnapshotDTO shop) {
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }
        if (shop.getUnavailableReason() != null) {
            throw new BusinessException(shop.getUnavailableReason());
        }
        return shop;
    }

    static ItemPriceSnapshotDTO findItem(ShopClient client, ShoppingCartItem row) {
        Long id =
                Objects.equals(row.getItemType(), ItemType.DISH)
                        ? row.getDishId()
                        : row.getSetmealId();
        return client.item(row.getItemType(), id);
    }
}
