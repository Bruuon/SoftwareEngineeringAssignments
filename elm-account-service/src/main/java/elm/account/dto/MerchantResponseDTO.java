package elm.account.dto;

import lombok.Data;

@Data
public class MerchantResponseDTO {
    private Long id;
    private String phone;
    private String merchantName;
    private String contactName;
    private Integer auditStatus;
    private Integer accountStatus;
    private String rejectReason;
}
