package elm.wallet.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalDate;

@Data
@TableName("virtual_wallets")
public class WalletAccount {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ownerId;
    private String ownerType;
    private BigDecimal principalBalance;
    private BigDecimal bonusBalance;
    private BigDecimal frozenBalance;
    private BigDecimal overdraftLimit;
    private BigDecimal usedOverdraft;
    private BigDecimal accruedInterest;
    private boolean vipFlag;
    private LocalDateTime overdraftSince;
    private LocalDate lastInterestDate;
}
