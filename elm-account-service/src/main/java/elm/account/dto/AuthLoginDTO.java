package elm.account.dto;

import lombok.Data;

@Data
public class AuthLoginDTO {
    private String role; // CUSTOMER / MERCHANT / ADMIN
    private String account; // 手机号或账号
    private String password;
}
