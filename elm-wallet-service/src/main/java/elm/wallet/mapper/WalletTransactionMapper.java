package elm.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import elm.wallet.entity.WalletTransaction;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface WalletTransactionMapper extends BaseMapper<WalletTransaction> {

    WalletTransaction find(@Param("bizNo") String bizNo, @Param("type") String type);
}
