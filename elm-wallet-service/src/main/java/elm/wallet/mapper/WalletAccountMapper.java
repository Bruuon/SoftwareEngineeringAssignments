package elm.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import elm.wallet.entity.WalletAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface WalletAccountMapper extends BaseMapper<WalletAccount> {

    WalletAccount lockOwner(@Param("ownerId") long ownerId, @Param("role") String role);

    WalletAccount lockId(long id);

    List<Long> borrowers();
}
