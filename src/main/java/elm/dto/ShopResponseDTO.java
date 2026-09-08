package elm.dto;

import lombok.Data;

@Data
public class ShopResponseDTO {
    private Long id;
    private Long merchantId;
    private String shopName;
    private String address;
    private String phone;
    private Integer auditStatus;
    private Integer businessStatus;
    private Integer platformStatus;
}