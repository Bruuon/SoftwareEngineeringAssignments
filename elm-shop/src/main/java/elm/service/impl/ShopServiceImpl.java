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
     * 商家修改店铺信息 —— 改为写入审核表，不直接修改 shops 表。
     *
     * 商家提交修改后，新数据暂存在 shop_audit 表中（status=0），
     * shops 表保持旧数据。管理员审核通过后，才把新数据同步到 shops 表。
     */
    @Override
    public void updateShop(ShopUpdateDTO dto, Long shopId, Long merchantId) {
        // 1. 校验店铺归属
        getOwnedShop(shopId, merchantId);

        // 2. 参数校验
        if (dto.getPhone() != null && !dto.getPhone().trim().isEmpty()) {
            validatePhone(dto.getPhone());
        }
        if (dto.getMinOrderAmount() != null && dto.getMinOrderAmount().signum() < 0) {
            throw new ParamException("起送价不能为负");
        }
        if (dto.getDeliveryFee() != null && dto.getDeliveryFee().signum() < 0) {
            throw new ParamException("配送费不能为负");
        }

        // 3. 检查是否已有待审核的修改申请
        ShopAudit existAudit = shopAuditMapper.selectOne(
                new LambdaQueryWrapper<ShopAudit>()
                        .eq(ShopAudit::getShopId, shopId)
                        .eq(ShopAudit::getStatus, 0)
        );
        if (existAudit != null) {
            throw new BusinessException("该店铺有正在审核中的修改申请，请等待审核");
        }

        // 4. 写入审核表，不直接修改 shops 表
        ShopAudit audit = new ShopAudit();
        audit.setShopId(shopId);
        audit.setMerchantId(merchantId);
        audit.setNewShopName(dto.getShopName());
        audit.setNewAddress(dto.getAddress());
        audit.setNewPhone(dto.getPhone());
        audit.setStatus(0);

        shopAuditMapper.insert(audit);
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