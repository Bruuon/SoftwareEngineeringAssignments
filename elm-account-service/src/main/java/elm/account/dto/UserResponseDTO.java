package elm.account.dto;

import lombok.Data;

@Data
public class UserResponseDTO {
    private Long id;
    private String phone;
    private String nickname;
    private Integer gender;
    private String avatar;
    private Integer status;
}
