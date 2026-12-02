package elm.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CouponOptionDTO {
    private String code;
    private String templateName;
    private Integer type;
    private BigDecimal faceValue;
    private BigDecimal threshold;
    private LocalDateTime validTo;
    private boolean usable;
    private BigDecimal discount;
    private String reason;
    private String target;
}
