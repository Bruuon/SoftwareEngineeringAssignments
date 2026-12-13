package elm.shop.service.impl;

import static elm.common.ShopStatus.*;
import static elm.shop.domain.CatalogStatus.*;
import static elm.shop.domain.ShopChanges.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.shop.domain.ShopAvailability;
import elm.shop.domain.ShopLocation;
import elm.shop.dto.ShopCreateDTO;
import elm.shop.dto.ShopResponseDTO;
import elm.shop.dto.ShopUpdateDTO;
import elm.shop.entity.Shop;
import elm.shop.entity.ShopAudit;
import elm.shop.mapper.ShopAuditMapper;
import elm.shop.mapper.ShopMapper;
import elm.shop.service.ShopService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShopServiceImpl implements ShopService {

    private final Clock clock;
    private final ShopMapper shopMapper;

    private final ShopAuditMapper shopAuditMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private elm.shop.service.ShopCatalogCache catalogCache;

    public void setCatalogCache(elm.shop.service.ShopCatalogCache catalogCache) {
        this.catalogCache = catalogCache;
    }

    @Override
    public Long createShop(ShopCreateDTO dto, Long merchantId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (dto.getShopName() == null || dto.getShopName().trim().isEmpty()) {
            throw new ParamException("店铺名称不能为空");
        }

        validatePhone(dto.getPhone());
        String address = trimToNull(dto.getAddress());
        if (address == null) {
            throw new ParamException("店铺地址不能为空");
        }
        ShopLocation location = ShopLocation.from(dto.getLongitude(), dto.getLatitude(), true);

        Shop shop = new Shop();
        shop.setMerchantId(merchantId);
        shop.setShopName(dto.getShopName().trim());
        shop.setAddress(address);
        location.applyTo(shop);
        shop.setPhone(dto.getPhone() != null ? dto.getPhone().trim() : null);
        shop.setAuditStatus(APPROVAL_PENDING);
        shop.setBusinessStatus(BUSINESS_RESTING);
        shop.setPlatformStatus(PLATFORM_ENABLED);

        shopMapper.insert(shop);
        return shop.getId();
    }

    /**
     * 商家修改店铺信息（CR-7 店铺信息变更审核 + B3 起送价配送费）。
     *
     * 分两类字段：
     *   - 名称 / 地址 / 地图位置：对外展示、需要平台把关。店铺已审核通过时不直接改 shops，先
     *     而是写一条 shop_audit 待审记录，管理员通过后才同步（拒绝则 shops 原样）；
     *     店铺尚未通过（待审核 / 已拒绝）时还谈不上"变更"，直接改，已拒绝的重置为待审核（SRS：允许修改后重提）。
     *   - 电话 / 起送价 / 配送费：经营参数，商家自主，直接落 shops。
     */
    @Override
    @Transactional
    public void updateShop(ShopUpdateDTO dto, Long shopId, Long merchantId) {
        Shop shop = lockOwnedShop(shopId, merchantId);

        if (dto.getPhone() != null && !dto.getPhone().trim().isEmpty()) {
            validatePhone(dto.getPhone());
        }
        if (dto.getMinOrderAmount() != null && dto.getMinOrderAmount().signum() < 0) {
            throw new ParamException("起送价不能为负");
        }
        if (dto.getDeliveryFee() != null && dto.getDeliveryFee().signum() < 0) {
            throw new ParamException("配送费不能为负");
        }

        String newName = trimToNull(dto.getShopName());
        String newAddress = trimToNull(dto.getAddress());
        boolean nameChanged = newName != null && !newName.equals(shop.getShopName());
        boolean addressChanged = newAddress != null && !newAddress.equals(shop.getAddress());
        ShopLocation location = ShopLocation.from(dto.getLongitude(), dto.getLatitude(), addressChanged);
        boolean locationChanged = location != null && !location.matches(shop);
        boolean approved = shop.getAuditStatus() != null && shop.getAuditStatus() == AUDIT_APPROVED;

        boolean needsAudit = approved && (nameChanged || addressChanged || locationChanged);
        if (needsAudit) {
            ShopAudit pending =
                    shopAuditMapper.selectOne(
                            new LambdaQueryWrapper<ShopAudit>()
                                    .eq(ShopAudit::getShopId, shopId)
                                    .eq(ShopAudit::getStatus, APPROVAL_PENDING));
            if (pending != null) {
                throw new BusinessException("该店铺有正在审核中的修改申请，请等待审核");
            }
        }

        if (applyDirectChanges(
                shop,
                dto,
                approved,
                nameChanged ? newName : null,
                addressChanged ? newAddress : null,
                locationChanged ? location : null)) {
            shopMapper.updateById(shop);
            invalidateDirectory();
        }

        // 地址有变更时，即使商家确认了同一坐标，也将坐标和地址一起提交。
        if (needsAudit) {
            ShopAudit audit = new ShopAudit();
            audit.setShopId(shopId);
            audit.setMerchantId(merchantId);
            audit.setNewShopName(nameChanged ? newName : null);
            audit.setNewAddress(addressChanged ? newAddress : null);
            if (addressChanged || locationChanged) {
                audit.setNewLongitude(location.longitude());
                audit.setNewLatitude(location.latitude());
            }
            audit.setStatus(APPROVAL_PENDING);
            shopAuditMapper.insert(audit);
        }
    }

    @Override
    @Transactional
    public void closeShop(Long shopId, Long merchantId) {
        Shop shop = lockOwnedShop(shopId, merchantId);

        if (shop.getBusinessStatus() == BUSINESS_SHUT_DOWN) {
            throw new ParamException("已关店不可操作");
        }
        if (shop.getBusinessStatus() == BUSINESS_TEMP_CLOSED) {
            throw new ParamException("店铺已处于临时闭店状态");
        }

        shop.setBusinessStatus(BUSINESS_TEMP_CLOSED);
        shopMapper.updateById(shop);
        invalidateDirectory();
    }

    @Override
    @Transactional
    public void openShop(Long shopId, Long merchantId) {
        Shop shop = lockOwnedShop(shopId, merchantId);

        if (shop.getBusinessStatus() == BUSINESS_SHUT_DOWN) {
            throw new ParamException("已关店不可恢复营业");
        }
        if (shop.getBusinessStatus() == BUSINESS_OPEN) {
            throw new ParamException("店铺已处于营业状态");
        }
        if (!Objects.equals(shop.getAuditStatus(), AUDIT_APPROVED)) {
            throw new ParamException("店铺审核通过后才能营业");
        }
        if (!Objects.equals(shop.getPlatformStatus(), PLATFORM_ENABLED)) {
            throw new ParamException("该店铺已被平台停用");
        }

        shop.setBusinessStatus(BUSINESS_OPEN);
        shopMapper.updateById(shop);
        invalidateDirectory();
    }

    @Override
    public List<ShopResponseDTO> getShopList(Long merchantId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        List<Shop> shops =
                shopMapper.selectList(
                        new LambdaQueryWrapper<Shop>()
                                .eq(Shop::getMerchantId, merchantId)
                                .orderByDesc(Shop::getCreatedAt));

        return shops.stream().map(ShopResponseDTO::from).collect(Collectors.toList());
    }

    @Override
    public List<ShopResponseDTO> listAll() {
        List<Shop> shops =
                shopMapper.selectList(
                        new LambdaQueryWrapper<Shop>().orderByDesc(Shop::getCreatedAt));
        return shops.stream().map(ShopResponseDTO::from).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void auditShop(Long shopId, Integer status, String reason) {
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }
        if (status == null || (status != AUDIT_APPROVED && status != APPROVAL_REJECTED)) {
            throw new ParamException("审核状态必须为1(通过)或2(拒绝)");
        }

        Shop shop = shopMapper.lockById(shopId);
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (shop.getAuditStatus() != APPROVAL_PENDING) {
            throw new ParamException("该店铺已审核，不可重复操作");
        }

        shop.setAuditStatus(status);
        shop.setReviewedAt(LocalDateTime.now(clock));
        shop.setBusinessStatus(BUSINESS_RESTING);

        if (status == APPROVAL_REJECTED) {
            shop.setRejectReason(reason);
        } else {
            shop.setRejectReason(null);
        }

        shopMapper.updateById(shop);
        invalidateDirectory();
    }

    private void invalidateDirectory() {
        if (catalogCache != null) {
            catalogCache.invalidateDirectoryAfterCommit();
        }
    }

    @Override
    public Shop getById(Long shopId) {
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }
        Shop shop = shopMapper.selectById(shopId);
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }
        return shop;
    }

    @Override
    public void assertOwnedBy(Long shopId, Long merchantId) {
        getOwnedShop(shopId, merchantId);
    }

    private static void requireIds(Long shopId, Long merchantId) {
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
    }

    private static Shop requireOwner(Shop shop, Long merchantId) {
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (!Objects.equals(shop.getMerchantId(), merchantId)) {
            throw new ForbiddenException("无权操作该店铺");
        }
        return shop;
    }

    @Override
    public Shop getOwnedShop(Long shopId, Long merchantId) {
        requireIds(shopId, merchantId);
        return requireOwner(shopMapper.selectById(shopId), merchantId);
    }

    private Shop lockOwnedShop(Long shopId, Long merchantId) {
        requireIds(shopId, merchantId);
        return requireOwner(shopMapper.lockById(shopId), merchantId);
    }

    @Override
    public void assertShopAvailable(Long shopId) {
        Shop shop = getById(shopId);
        String reason = ShopAvailability.unavailableReason(shop);
        if (reason != null) {
            throw new BusinessException(reason);
        }
    }

    @Override
    public boolean isAvailable(Long shopId) {
        if (shopId == null) {
            return false;
        }
        Shop shop = shopMapper.selectById(shopId);
        return shop != null && ShopAvailability.unavailableReason(shop) == null;
    }
}
