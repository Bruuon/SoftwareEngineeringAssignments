package elm.wallet.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import elm.wallet.domain.VirtualWallet;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("virtual_wallets")
public class WalletAccount {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long ownerId;
    private String ownerType;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private String ledgerVersion;
    private BigDecimal principalBalance;
    private BigDecimal bonusBalance;
    private BigDecimal frozenBalance;
    private BigDecimal overdraftLimit;
    private BigDecimal usedOverdraft;
    private BigDecimal accruedInterest;
    private boolean vipFlag;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private LocalDateTime overdraftSince;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private LocalDate lastInterestDate;

    public VirtualWallet toDomain() {
        return new VirtualWallet(
                principalBalance,
                bonusBalance,
                frozenBalance,
                overdraftLimit,
                usedOverdraft,
                accruedInterest,
                overdraftSince,
                lastInterestDate);
    }

    public void apply(VirtualWallet wallet) {
        principalBalance = wallet.principalBalance();
        bonusBalance = wallet.bonusBalance();
        frozenBalance = wallet.frozenBalance();
        overdraftLimit = wallet.overdraftLimit();
        usedOverdraft = wallet.usedOverdraft();
        accruedInterest = wallet.accruedInterest();
        overdraftSince = wallet.overdraftSince();
        lastInterestDate = wallet.lastInterestDate();
    }
}
