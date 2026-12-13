package elm.shop.service.impl;

import static elm.common.ShopStatus.*;
import static elm.shop.domain.CatalogStatus.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.common.PageResult;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.shop.domain.ShopLocation;
import elm.shop.dto.ShopAuditListItemDTO;
import elm.shop.entity.Shop;
import elm.shop.entity.ShopAudit;
import elm.shop.mapper.ShopAuditMapper;
import elm.shop.mapper.ShopMapper;
import elm.shop.service.ShopAuditService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShopAuditServiceImpl implements ShopAuditService {

    private final ShopAuditMapper shopAuditMapper;

    private final ShopMapper shopMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private elm.shop.service.ShopCatalogCache catalogCache;

    public void setCatalogCache(elm.shop.service.ShopCatalogCache catalogCache) {
        this.catalogCache = catalogCache;
    }

    @Override
    @Transactional
    public void audit(Long auditId, Integer status, String reason) {
        if (auditId == null) {
            throw new ParamException("审核记录ID不能为空");
        }
        if (status == null || (status != AUDIT_APPROVED && status != APPROVAL_REJECTED)) {
            throw new ParamException("审核状态必须为1(通过)或2(拒绝)");
        }

        ShopAudit audit = shopAuditMapper.lockById(auditId);
        if (audit == null) {
            throw new NotFoundException("审核记录不存在");
        }
        if (audit.getStatus() != APPROVAL_PENDING) {
            throw new ParamException("该申请已审核，不可重复操作");
        }

        // 更新审核记录
        audit.setStatus(status);
        audit.setReason(reason);
        shopAuditMapper.updateById(audit);

        Shop shop = shopMapper.lockById(audit.getShopId());
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (status == AUDIT_APPROVED) {
            // 审核通过：同步新数据到 shops 表
            if (audit.getNewShopName() != null && !audit.getNewShopName().trim().isEmpty()) {
                shop.setShopName(audit.getNewShopName().trim());
            }
            if (audit.getNewAddress() != null && !audit.getNewAddress().trim().isEmpty()) {
                shop.setAddress(audit.getNewAddress().trim());
            }
            ShopLocation location =
                    ShopLocation.from(audit.getNewLongitude(), audit.getNewLatitude(), false);
            if (location != null) {
                location.applyTo(shop);
            }
            if (audit.getNewPhone() != null && !audit.getNewPhone().trim().isEmpty()) {
                shop.setPhone(audit.getNewPhone().trim());
            }

            // 审核通过：audit_status 统一设为 1，清空拒绝原因
            shop.setAuditStatus(AUDIT_APPROVED);
            shop.setRejectReason(null);

            shopMapper.updateById(shop);
            if (catalogCache != null) {
                catalogCache.invalidateDirectoryAfterCommit();
            }
        } else {
            // 审核拒绝
            // 如果店铺原本是"待审核"（0），拒绝后设为"已拒绝"（2）
            // 如果店铺原本是"已通过"（1），保持 1
            if (shop.getAuditStatus() != null && shop.getAuditStatus() == APPROVAL_PENDING) {
                shop.setAuditStatus(APPROVAL_REJECTED);
                shop.setRejectReason(reason);
                shopMapper.updateById(shop);
                if (catalogCache != null) {
                    catalogCache.invalidateDirectoryAfterCommit();
                }
            }
        }
    }

    @Override
    public PageResult<ShopAuditListItemDTO> listAudits(
            Integer status, Integer page, Integer pageSize) {
        int p = (page == null || page < 1) ? 1 : page;
        int ps = (pageSize == null || pageSize < 1) ? 10 : pageSize;

        LambdaQueryWrapper<ShopAudit> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(status != null, ShopAudit::getStatus, status)
                .orderByDesc(ShopAudit::getCreatedAt);

        Page<ShopAudit> pageObj = new Page<>(p, ps);
        shopAuditMapper.selectPage(pageObj, wrapper);

        List<ShopAuditListItemDTO> records =
                pageObj.getRecords().stream().map(this::toListItemDTO).collect(Collectors.toList());

        return new PageResult<>(records, pageObj.getTotal(), p, ps);
    }

    private ShopAuditListItemDTO toListItemDTO(ShopAudit audit) {
        ShopAuditListItemDTO dto = new ShopAuditListItemDTO();
        dto.setId(audit.getId());
        dto.setShopId(audit.getShopId());
        dto.setNewShopName(audit.getNewShopName());
        dto.setNewAddress(audit.getNewAddress());
        dto.setNewLongitude(audit.getNewLongitude());
        dto.setNewLatitude(audit.getNewLatitude());
        dto.setNewPhone(audit.getNewPhone());
        dto.setStatus(audit.getStatus());
        dto.setReason(audit.getReason());
        dto.setCreatedAt(audit.getCreatedAt());

        // 查询店铺当前信息（旧数据）
        Shop shop = shopMapper.selectById(audit.getShopId());
        if (shop != null) {
            dto.setShopName(shop.getShopName());
            dto.setOldAddress(shop.getAddress());
            dto.setOldLongitude(shop.getLongitude());
            dto.setOldLatitude(shop.getLatitude());
            dto.setOldPhone(shop.getPhone());
        }

        return dto;
    }
}
