package elm.account.dto;

import lombok.Data;

@Data
public class MerchantRegisterDTO {
    private String phone;
    private String password;
    private String merchantName;
    private String contactName;
}
