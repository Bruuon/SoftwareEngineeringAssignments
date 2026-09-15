package elm.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import elm.common.PageResult;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.dto.ShopAuditListItemDTO;
import elm.entity.Shop;
import elm.entity.ShopAudit;
import elm.mapper.ShopAuditMapper;
import elm.mapper.ShopMapper;
import elm.service.ShopAuditService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ShopAuditServiceImpl implements ShopAuditService {

    @Autowired
    private ShopAuditMapper shopAuditMapper;

    @Autowired
    private ShopMapper shopMapper;

    @Override
    @Transactional
    public void audit(Long auditId, Integer status, String reason) {
        if (auditId == null) {
            throw new ParamException("审核记录ID不能为空");
        }
        if (status == null || (status != 1 && status != 2)) {
            throw new ParamException("审核状态必须为1(通过)或2(拒绝)");
        }

        ShopAudit audit = shopAuditMapper.selectById(auditId);
        if (audit == null) {
            throw new NotFoundException("审核记录不存在");
        }
        if (audit.getStatus() != 0) {
            throw new ParamException("该申请已审核，不可重复操作");
        }

        // 更新审核记录
        audit.setStatus(status);
        audit.setReason(reason);
        shopAuditMapper.updateById(audit);

        Shop shop = shopMapper.selectById(audit.getShopId());
        if (shop == null) {
            throw new NotFoundException("店铺不存在");
        }

        if (status == 1) {
            // 审核通过：同步新数据到 shops 表
            if (audit.getNewShopName() != null && !audit.getNewShopName().trim().isEmpty()) {
                shop.setShopName(audit.getNewShopName().trim());
            }
            if (audit.getNewAddress() != null && !audit.getNewAddress().trim().isEmpty()) {
                shop.setAddress(audit.getNewAddress().trim());
            }
            if (audit.getNewPhone() != null && !audit.getNewPhone().trim().isEmpty()) {
                shop.setPhone(audit.getNewPhone().trim());
            }

            // 审核通过：audit_status 统一设为 1，清空拒绝原因
            shop.setAuditStatus(1);
            shop.setRejectReason(null);

            shopMapper.updateById(shop);
        } else {
            // 审核拒绝
            // 如果店铺原本是"待审核"（0），拒绝后设为"已拒绝"（2）
            // 如果店铺原本是"已通过"（1），保持 1
            if (shop.getAuditStatus() != null && shop.getAuditStatus() == 0) {
                shop.setAuditStatus(2);
                shop.setRejectReason(reason);
                shopMapper.updateById(shop);
            }
        }
    }

    @Override
    public PageResult<ShopAuditListItemDTO> listAudits(Integer status, Integer page, Integer pageSize) {
        int p = (page == null || page < 1) ? 1 : page;
        int ps = (pageSize == null || pageSize < 1) ? 10 : pageSize;

        LambdaQueryWrapper<ShopAudit> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(status != null, ShopAudit::getStatus, status)
               .orderByDesc(ShopAudit::getCreatedAt);

        Page<ShopAudit> pageObj = new Page<>(p, ps);
        shopAuditMapper.selectPage(pageObj, wrapper);

        List<ShopAuditListItemDTO> records = pageObj.getRecords().stream()
                .map(this::toListItemDTO)
                .collect(Collectors.toList());

        return new PageResult<>(records, pageObj.getTotal(), p, ps);
    }

    private ShopAuditListItemDTO toListItemDTO(ShopAudit audit) {
        ShopAuditListItemDTO dto = new ShopAuditListItemDTO();
        dto.setId(audit.getId());
        dto.setShopId(audit.getShopId());
        dto.setNewShopName(audit.getNewShopName());
        dto.setNewAddress(audit.getNewAddress());
        dto.setNewPhone(audit.getNewPhone());
        dto.setStatus(audit.getStatus());
        dto.setReason(audit.getReason());
        dto.setCreatedAt(audit.getCreatedAt());

        // 查询店铺当前信息（旧数据）
        Shop shop = shopMapper.selectById(audit.getShopId());
        if (shop != null) {
            dto.setShopName(shop.getShopName());
            dto.setOldAddress(shop.getAddress());
            dto.setOldPhone(shop.getPhone());
        }

        return dto;
    }
}