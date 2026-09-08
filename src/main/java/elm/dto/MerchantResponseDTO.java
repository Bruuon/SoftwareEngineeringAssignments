package elm.dto;

import lombok.Data;

@Data
public class MerchantResponseDTO {
    private Long id;
    private String username;
    private String merchantName;
    private String phone;
    private String address;
    private Integer status;
}