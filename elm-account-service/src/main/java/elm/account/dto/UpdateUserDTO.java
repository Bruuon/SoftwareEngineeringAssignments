package elm.account.dto;

import lombok.Data;

@Data
public class UpdateUserDTO {
    private String nickname;
    private Integer gender;
    private String avatar;
}
