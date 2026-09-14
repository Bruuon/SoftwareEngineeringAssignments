package elm.coupon.dto;

import lombok.Data;

/**
 * 膨胀入参。requestId 必填：用户网络卡顿连点五次，只能膨胀一次，靠它去重。
 */
@Data
public class InflateDTO {

    private String requestId;
}
