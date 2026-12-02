package elm.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopTradeSnapshotDTO {
    private String shopName;
    private BigDecimal minOrderAmount;
    private BigDecimal deliveryFee;
    private String unavailableReason;
    private Long merchantId;

    public ShopTradeSnapshotDTO(String shopName, BigDecimal minimum, BigDecimal fee, String reason) {
        this(shopName, minimum, fee, reason, null);
    }
}
