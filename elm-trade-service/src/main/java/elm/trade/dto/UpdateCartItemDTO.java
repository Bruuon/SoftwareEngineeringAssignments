package elm.trade.dto;

import lombok.Data;

/** 修改购物车条目数量。quantity 为 0 表示移除该条目。 */
@Data
public class UpdateCartItemDTO {

    private Integer quantity;
}
