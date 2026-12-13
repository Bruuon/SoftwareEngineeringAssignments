package elm.shop.service;

import static elm.common.ShopStatus.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageResult;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.shop.dto.ShopListItemDTO;
import elm.shop.dto.ShopMapPointDTO;
import elm.shop.entity.Shop;
import elm.shop.mapper.ShopMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** 顾客可见的店铺目录和详情。 */
@Service
@RequiredArgsConstructor
public class ShopCatalog {

    private final ShopMapper shopMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ShopCatalogCache catalogCache;

    public void setCatalogCache(ShopCatalogCache catalogCache) {
        this.catalogCache = catalogCache;
    }

    public PageResult<ShopListItemDTO> listAvailableShops(
            Integer status, Integer page, Integer pageSize) {
        return listAvailableShops(status, null, page, pageSize);
    }

    public PageResult<ShopListItemDTO> listAvailableShops(
            Integer status, String keyword, Integer page, Integer pageSize) {
        int p = (page == null || page < 1) ? 1 : page;
        int ps = (pageSize == null || pageSize < 1) ? 10 : pageSize;
        String trimmedKeyword = keyword == null ? null : keyword.trim();

        LambdaQueryWrapper<Shop> wrapper = approvedEnabledShops()
                .ne(Shop::getBusinessStatus, BUSINESS_SHUT_DOWN)
                .eq(status != null, Shop::getBusinessStatus, status);

        if (trimmedKeyword != null && !trimmedKeyword.isEmpty()) {
            wrapper.and(
                    q ->
                            q.like(Shop::getShopName, trimmedKeyword)
                                    .or()
                                    .like(Shop::getAddress, trimmedKeyword)
                                    .or()
                                    .like(Shop::getDescription, trimmedKeyword));
        }

        wrapper.orderByDesc(Shop::getCreatedAt);

        Page<Shop> pageObj = new Page<>(p, ps);
        shopMapper.selectPage(pageObj, wrapper);

        List<ShopListItemDTO> records =
                pageObj.getRecords().stream()
                        .map(ShopListItemDTO::from)
                        .collect(Collectors.toList());

        return new PageResult<>(records, pageObj.getTotal(), p, ps);
    }

    public List<ShopMapPointDTO> listMapPoints() {
        return shopMapper.selectList(approvedEnabledShops()
                        .eq(Shop::getBusinessStatus, BUSINESS_OPEN)
                        .select(Shop::getId, Shop::getShopName, Shop::getAddress, Shop::getBusinessStatus,
                                Shop::getLongitude, Shop::getLatitude)
                        .isNotNull(Shop::getLongitude)
                        .isNotNull(Shop::getLatitude)
                        .orderByAsc(Shop::getId))
                .stream()
                .map(ShopMapPointDTO::from)
                .toList();
    }

    private LambdaQueryWrapper<Shop> approvedEnabledShops() {
        return new LambdaQueryWrapper<Shop>()
                .eq(Shop::getAuditStatus, AUDIT_APPROVED)
                .eq(Shop::getPlatformStatus, PLATFORM_ENABLED);
    }

    public ShopListItemDTO getCustomerShopDetail(Long shopId) {
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        Shop shop = shopMapper.selectById(shopId);
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (!Objects.equals(shop.getAuditStatus(), AUDIT_APPROVED)
                || !Objects.equals(shop.getPlatformStatus(), PLATFORM_ENABLED)
                || Objects.equals(shop.getBusinessStatus(), BUSINESS_SHUT_DOWN)) {
            throw new NotFoundException("店铺不存在");
        }

        return ShopListItemDTO.from(shop);
    }
}
