package elm.shop.service;

import elm.common.PageResult;
import elm.shop.dto.ShopAuditListItemDTO;

public interface ShopAuditService {

    /**
     * 管理员审核店铺修改申请
     *
     * @param auditId 审核记录ID
     * @param status  1-通过 2-拒绝
     * @param reason  拒绝原因（拒绝时填写）
     */
    void audit(Long auditId, Integer status, String reason);

    /**
     * 管理员分页查询店铺修改申请
     *
     * @param status 0-待审核 1-已通过 2-已拒绝，null 查全部
     */
    PageResult<ShopAuditListItemDTO> listAudits(Integer status, Integer page, Integer pageSize);
}
