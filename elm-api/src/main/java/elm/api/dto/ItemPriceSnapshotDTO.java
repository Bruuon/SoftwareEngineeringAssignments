package elm.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ItemPriceSnapshotDTO {
    private Long id;
    private Long shopId;
    private Long categoryId;
    private String name;
    private String image;
    private BigDecimal price;
    private Integer stock;
    private Integer status;
}
