package elm.dto;

import lombok.Data;

@Data
public class UpdateUserDTO 
{
    private String nickname;
    private String gender;
    private String avatar;
}