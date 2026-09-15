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

    // ===== 核心功能 =====

    @Override
    public Long createShop(ShopCreateDTO dto, Long merchantId) {
        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }
        if (dto.getShopName() == null || dto.getShopName().trim().isEmpty()) {
            throw new ParamException("店铺名称不能为空");
        }

        // 校验电话格式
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

    /**
     * 校验联系电话格式：必须是 11 位手机号
     */
    private void validatePhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return;
        }
        String trimmed = phone.trim();
        if (!trimmed.matches("^1[3-9]\\d{9}$")) {
            throw new ParamException("联系电话格式不正确，应为 11 位手机号");
        }
    }


        @Override
    public void updateShop(ShopUpdateDTO dto, Long shopId, Long merchantId) {
        Shop shop = getOwnedShop(shopId, merchantId);

        boolean nameOrAddressChanged = false;

        if (dto.getShopName() != null && !dto.getShopName().trim().isEmpty()
                && !dto.getShopName().trim().equals(shop.getShopName())) {
            shop.setShopName(dto.getShopName().trim());
            nameOrAddressChanged = true;
        }
        if (dto.getAddress() != null && !dto.getAddress().trim().isEmpty()
                && !dto.getAddress().trim().equals(shop.getAddress())) {
            shop.setAddress(dto.getAddress().trim());
            nameOrAddressChanged = true;
        }

        if (dto.getPhone() != null && !dto.getPhone().trim().isEmpty()) {
            validatePhone(dto.getPhone());   // 校验电话格式
            shop.setPhone(dto.getPhone().trim());
        }

        if (dto.getPhone() != null && !dto.getPhone().trim().isEmpty()) {
            shop.setPhone(dto.getPhone().trim());
        }
        // 起送价与配送费：0 合法（不设），负数不行
        if (dto.getMinOrderAmount() != null) {
            if (dto.getMinOrderAmount().signum() < 0) {
                throw new ParamException("起送价不能为负");
            }
            shop.setMinOrderAmount(dto.getMinOrderAmount());
        }
        if (dto.getDeliveryFee() != null) {
            if (dto.getDeliveryFee().signum() < 0) {
                throw new ParamException("配送费不能为负");
            }
            shop.setDeliveryFee(dto.getDeliveryFee());
        }

        Integer auditStatus = shop.getAuditStatus();
        if (auditStatus != null && auditStatus == 0) {
            // 待审核中：不改状态，管理员看到的就是最新版本
        } else if (auditStatus != null && auditStatus == 1 && nameOrAddressChanged) {
            // 已通过 + 改了名称/地址 → 重置为待审核
            shop.setAuditStatus(0);
            shop.setBusinessStatus(0);
            shop.setRejectReason(null);
        } else if (auditStatus != null && auditStatus == 2) {
            // 已拒绝 → 修改即视为重新提交，重置为待审核
            shop.setAuditStatus(0);
            shop.setBusinessStatus(0);
            shop.setRejectReason(null);
        }

        shopMapper.updateById(shop);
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

        // 两种情况都重置为休息中，营业状态由商家在审核通过后手动开启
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

    /**
     * 店铺能否被下单，是全平台唯一的判定入口——购物车、订单、商品都走这里，
     * 规则变更只改本方法。
     *
     * 抛 BusinessException 而不是 ForbiddenException：403 表达的是「你没有权限」，
     * 是关于人的；店铺打烊换谁来都不接单，是资源当前状态与请求冲突，语义上属于 409。
     * assertOwnedBy 那种「这家店不是你的」才是真正的 403。
     */
    @Override
    public void assertShopAvailable(Long shopId) {
        Shop shop = getById(shopId);
        String reason = unavailableReason(shop);
        if (reason != null) {
            throw new BusinessException(reason);
        }
    }

    /**
     * 与 assertShopAvailable 同一套规则，只是返回布尔值。
     * 购物车列表要逐店标记能否结算，一家店打烊不该让整个接口失败。
     */
    @Override
    public boolean isAvailable(Long shopId) {
        if (shopId == null) {
            return false;
        }
        Shop shop = shopMapper.selectById(shopId);
        return shop != null && unavailableReason(shop) == null;
    }

    /** 不可下单的原因，可下单时返回 null。规则的唯一定义处 */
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

        // 与列表可见规则一致：审核通过、平台启用、未关店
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