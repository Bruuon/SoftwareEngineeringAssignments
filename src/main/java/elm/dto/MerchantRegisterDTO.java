package elm.dto;

import lombok.Data;

@Data
public class MerchantRegisterDTO {
    private String username;
    private String password;
    private String merchantName;
    private String phone;
    private String address;
}