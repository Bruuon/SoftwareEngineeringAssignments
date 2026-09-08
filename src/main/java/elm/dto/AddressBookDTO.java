package elm.dto;

import lombok.Data;

/**
 * 收货地址新增/修改入参。userId 取自登录态，不从请求体读。
 */
@Data
public class AddressBookDTO {

    private String consignee;

    private String phone;

    private String region;

    private String addressDetail;

    private String label;

    /** 0否，1是 */
    private Integer isDefault;
}
