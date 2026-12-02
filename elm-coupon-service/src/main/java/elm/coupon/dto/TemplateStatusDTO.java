package elm.coupon.dto;

import lombok.Data;

/** 模板状态变更入参，取值见 TemplateStatus：1 上线、2 暂停、3 结束 */
@Data
public class TemplateStatusDTO {

    private Integer status;
}
