package elm.wallet.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("wallet_transactions")
public class WalletTransaction {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String bizNo;
    private String txNo;
    private String txType;
    private String status;
    private String remark;
    private Long fromWalletId;
    private Long toWalletId;
    private BigDecimal amount;
    private BigDecimal bonusDelta;
    private BigDecimal principalDelta;
    private BigDecimal overdraftDelta;
    private BigDecimal feeAmount;
    private LocalDateTime createdAt;
}
