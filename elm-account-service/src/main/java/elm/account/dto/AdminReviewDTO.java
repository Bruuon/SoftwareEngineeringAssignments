package elm.account.dto;

import lombok.Data;

@Data
public class AdminReviewDTO {
    private Integer status; // 1-通过 2-拒绝
    private String reason; // 拒绝原因（可选）
}
