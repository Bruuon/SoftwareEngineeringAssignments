package elm.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单列表项。不含明细，明细走详情接口。
 */
@Data
public class OrderVO {

    private Long id;

    private String orderNo;

    private Long shopId;

    private String shopName;

    /** 见 OrderStatus */
    private Integer status;

    private BigDecimal amount;

    private String remark;

    private String consignee;

    private String phone;

    private String region;

    private String addressDetail;

    private LocalDateTime createdAt;
}
