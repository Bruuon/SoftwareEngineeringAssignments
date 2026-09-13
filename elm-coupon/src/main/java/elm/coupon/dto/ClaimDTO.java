package elm.coupon.dto;

import lombok.Data;

/**
 * 领取入参。requestId 是客户端生成的幂等键（如 UUID）：网络重试带同一个值，服务端只发一张。
 */
@Data
public class ClaimDTO {

    private Long templateId;

    private String requestId;
}
