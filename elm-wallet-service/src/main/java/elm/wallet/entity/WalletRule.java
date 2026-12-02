package elm.wallet.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("wallet_rules")
public class WalletRule {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String kind;
    private BigDecimal thresholdAmount;
    private BigDecimal rewardAmount;
    private BigDecimal feeRate;
    private BigDecimal minimumFee;
    private BigDecimal defaultLimit;
    private BigDecimal dailyRate;
    private Integer graceDays;
    private Boolean enabled;
}
