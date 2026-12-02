package elm.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.wallet.entity.WalletTransaction;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface WalletTransactionMapper extends BaseMapper<WalletTransaction> {

    @Select(
            "SELECT * FROM wallet_transactions WHERE biz_no = #{bizNo} AND tx_type = #{type} FOR"
                    + " UPDATE")
    WalletTransaction find(@Param("bizNo") String bizNo, @Param("type") String type);
}
