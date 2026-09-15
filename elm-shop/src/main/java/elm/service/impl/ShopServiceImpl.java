package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.common.PageResult;
import elm.common.exception.BusinessException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.ShopCreateDTO;
import elm.dto.ShopListItemDTO;
import elm.dto.ShopResponseDTO;
import elm.dto.ShopUpdateDTO;
import elm.entity.Shop;
import elm.entity.ShopAudit;
import elm.mapper.ShopAuditMapper;
import elm.mapper.ShopMapper;
import elm.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ShopServiceImpl implements ShopService {

    @Autowired
    private ShopMapper shopMapper;

    @Autowired
    private ShopAuditMapper shopAuditMapper;

    // ===== 核心功能 =====

    @Override
    public Long createShop(ShopCreateDTO dto, Long merchantId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (dto.getShopName() == null || dto.getShopName().trim().isEmpty()) {
            throw new ParamException("店铺名称不能为空");
        }

        validatePhone(dto.getPhone());

        Shop shop = new Shop();
        shop.setMerchantId(merchantId);
        shop.setShopName(dto.getShopName().trim());
        shop.setAddress(dto.getAddress() != null ? dto.getAddress().trim() : null);
        shop.setPhone(dto.getPhone() != null ? dto.getPhone().trim() : null);
        shop.setAuditStatus(0);
        shop.setBusinessStatus(0);
        shop.setPlatformStatus(1);

        shopMapper.insert(shop);
        return shop.getId();
    }

    private void validatePhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return;
        }
        String trimmed = phone.trim();
        if (!trimmed.matches("^1[3-9]\\d{9}$")) {
            throw new ParamException("联系电话格式不正确，应为 11 位手机号");
        }
    }

    /**
     * 商家修改店铺信息（CR-7 店铺信息变更审核 + B3 起送价配送费）。
     *
     * 分两类字段：
     *   - 名称 / 地址：对外展示、需要平台把关。店铺已审核通过时不直接改 shops，
     *     而是写一条 shop_audit 待审记录，管理员通过后才同步（拒绝则 shops 原样）；
     *     店铺尚未通过（待审核 / 已拒绝）时还谈不上"变更"，直接改，已拒绝的重置为待审核（SRS：允许修改后重提）。
     *   - 电话 / 起送价 / 配送费：经营参数，商家自主，直接落 shops。
     */
    @Override
    public void updateShop(ShopUpdateDTO dto, Long shopId, Long merchantId) {
        Shop shop = getOwnedShop(shopId, merchantId);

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
        boolean approved = shop.getAuditStatus() != null && shop.getAuditStatus() == 1;

        boolean needsAudit = approved && (nameChanged || addressChanged);
        if (needsAudit) {
            ShopAudit pending = shopAuditMapper.selectOne(new LambdaQueryWrapper<ShopAudit>()
                    .eq(ShopAudit::getShopId, shopId)
                    .eq(ShopAudit::getStatus, 0));
            if (pending != null) {
                throw new BusinessException("该店铺有正在审核中的修改申请，请等待审核");
            }
        }

        // 直接生效的部分
        boolean direct = false;
        if (!approved && nameChanged) {
            shop.setShopName(newName);
            direct = true;
        }
        if (!approved && addressChanged) {
            shop.setAddress(newAddress);
            direct = true;
        }
        if (dto.getPhone() != null && !dto.getPhone().trim().isEmpty()) {
            shop.setPhone(dto.getPhone().trim());
            direct = true;
        }
        if (dto.getMinOrderAmount() != null) {
            shop.setMinOrderAmount(dto.getMinOrderAmount());
            direct = true;
        }
        if (dto.getDeliveryFee() != null) {
            shop.setDeliveryFee(dto.getDeliveryFee());
            direct = true;
        }
        // 已拒绝的店铺任何修改都视为重新提交
        if (shop.getAuditStatus() != null && shop.getAuditStatus() == 2) {
            shop.setAuditStatus(0);
            shop.setBusinessStatus(0);
            shop.setRejectReason(null);
            direct = true;
        }
        if (direct) {
            shopMapper.updateById(shop);
        }

        // 进审核的部分：只放变了的名称 / 地址，审核通过时按非空字段同步
        if (needsAudit) {
            ShopAudit audit = new ShopAudit();
            audit.setShopId(shopId);
            audit.setMerchantId(merchantId);
            audit.setNewShopName(nameChanged ? newName : null);
            audit.setNewAddress(addressChanged ? newAddress : null);
            audit.setStatus(0);
            shopAuditMapper.insert(audit);
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Override
    public void closeShop(Long shopId, Long merchantId) {
        Shop shop = getOwnedShop(shopId, merchantId);

        if (shop.getBusinessStatus() == 3) {
            throw new ParamException("已关店不可操作");
        }
        if (shop.getBusinessStatus() == 2) {
            throw new ParamException("店铺已处于临时闭店状态");
        }

        shop.setBusinessStatus(2);
        shopMapper.updateById(shop);
    }

    @Override
    public void openShop(Long shopId, Long merchantId) {
        Shop shop = getOwnedShop(shopId, merchantId);

        if (shop.getBusinessStatus() == 3) {
            throw new ParamException("已关店不可恢复营业");
        }
        if (shop.getBusinessStatus() != 2) {
            throw new ParamException("当前店铺不是临时闭店状态，无需恢复");
        }

        shop.setBusinessStatus(1);
        shopMapper.updateById(shop);
    }

    @Override
    public List<ShopResponseDTO> getShopList(Long merchantId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        List<Shop> shops = shopMapper.selectList(
                new LambdaQueryWrapper<Shop>()
                        .eq(Shop::getMerchantId, merchantId)
                        .orderByDesc(Shop::getCreatedAt)
        );

        return shops.stream()
                .map(this::toResponseDTO)
                .collect(Collectors.toList());
    }

    @Override
    public List<ShopResponseDTO> listAll() {
        List<Shop> shops = shopMapper.selectList(
                new LambdaQueryWrapper<Shop>().orderByDesc(Shop::getCreatedAt)
        );
        return shops.stream()
                .map(this::toResponseDTO)
                .collect(Collectors.toList());
    }

    @Override
    public void auditShop(Long shopId, Integer status, String reason) {
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }
        if (status == null || (status != 1 && status != 2)) {
            throw new ParamException("审核状态必须为1(通过)或2(拒绝)");
        }

        Shop shop = shopMapper.selectById(shopId);
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (shop.getAuditStatus() != 0) {
            throw new ParamException("该店铺已审核，不可重复操作");
        }

        shop.setAuditStatus(status);
        shop.setReviewedAt(java.time.LocalDateTime.now());
        shop.setBusinessStatus(0);

        if (status == 2) {
            shop.setRejectReason(reason);
        } else {
            shop.setRejectReason(null);
        }

        shopMapper.updateById(shop);
    }

    @Override
    public PageResult<ShopListItemDTO> listAvailableShops(Integer status, Integer page, Integer pageSize) {
        int p = (page == null || page < 1) ? 1 : page;
        int ps = (pageSize == null || pageSize < 1) ? 10 : pageSize;

        LambdaQueryWrapper<Shop> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Shop::getAuditStatus, 1)
               .eq(Shop::getPlatformStatus, 1)
               .ne(Shop::getBusinessStatus, 3)
               .eq(status != null, Shop::getBusinessStatus, status)
               .orderByDesc(Shop::getCreatedAt);

        Page<Shop> pageObj = new Page<>(p, ps);
        shopMapper.selectPage(pageObj, wrapper);

        List<ShopListItemDTO> records = pageObj.getRecords().stream()
                .map(this::toListItemDTO)
                .collect(Collectors.toList());

        return new PageResult<>(records, pageObj.getTotal(), p, ps);
    }

    // ===== M3/M4/M5/M6 依赖方法 =====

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
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        Shop shop = shopMapper.selectById(shopId);
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (!shop.getMerchantId().equals(merchantId)) {
            throw new ForbiddenException("无权操作该店铺");
        }
    }

    @Override
    public Shop getOwnedShop(Long shopId, Long merchantId) {
        assertOwnedBy(shopId, merchantId);
        return shopMapper.selectById(shopId);
    }

    @Override
    public void assertShopAvailable(Long shopId) {
        Shop shop = getById(shopId);
        String reason = unavailableReason(shop);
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
        return shop != null && unavailableReason(shop) == null;
    }

    private String unavailableReason(Shop shop) {
        if (shop.getBusinessStatus() == 3) {
            return "该店铺已关店，不可下单";
        }
        if (shop.getBusinessStatus() == 2) {
            return "该店铺临时闭店中，不可下单";
        }
        if (shop.getBusinessStatus() == 0) {
            return "该店铺休息中，不可下单";
        }
        if (shop.getPlatformStatus() == 0) {
            return "该店铺已被平台停用";
        }
        if (shop.getAuditStatus() != 1) {
            return "该店铺审核未通过";
        }
        return null;
    }

    @Override
    public String getShopName(Long shopId) {
        Shop shop = getById(shopId);
        return shop.getShopName();
    }

    // ===== 私有方法 =====

    private ShopResponseDTO toResponseDTO(Shop shop) {
        ShopResponseDTO dto = new ShopResponseDTO();
        dto.setId(shop.getId());
        dto.setMerchantId(shop.getMerchantId());
        dto.setShopName(shop.getShopName());
        dto.setAddress(shop.getAddress());
        dto.setPhone(shop.getPhone());
        dto.setAuditStatus(shop.getAuditStatus());
        dto.setBusinessStatus(shop.getBusinessStatus());
        dto.setPlatformStatus(shop.getPlatformStatus());
        dto.setMinOrderAmount(shop.getMinOrderAmount());
        dto.setDeliveryFee(shop.getDeliveryFee());
        return dto;
    }

    private ShopListItemDTO toListItemDTO(Shop shop) {
        ShopListItemDTO dto = new ShopListItemDTO();
        dto.setId(shop.getId());
        dto.setShopName(shop.getShopName());
        dto.setAddress(shop.getAddress());
        dto.setPhone(shop.getPhone());
        dto.setDescription(shop.getDescription());
        dto.setLogo(shop.getLogo());
        dto.setBusinessStatus(shop.getBusinessStatus());
        dto.setMinOrderAmount(shop.getMinOrderAmount());
        dto.setDeliveryFee(shop.getDeliveryFee());
        return dto;
    }

    @Override
    public ShopListItemDTO getCustomerShopDetail(Long shopId) {
        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        Shop shop = shopMapper.selectById(shopId);
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (shop.getAuditStatus() == null || shop.getAuditStatus() != 1) {
            throw new NotFoundException("店铺不存在");
        }
        if (shop.getPlatformStatus() == null || shop.getPlatformStatus() != 1) {
            throw new NotFoundException("店铺不存在");
        }
        if (shop.getBusinessStatus() != null && shop.getBusinessStatus() == 3) {
            throw new NotFoundException("店铺不存在");
        }

        return toListItemDTO(shop);
    }
}