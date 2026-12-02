package elm.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import elm.wallet.entity.WalletAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface WalletAccountMapper extends BaseMapper<WalletAccount> {

    @Select("SELECT * FROM virtual_wallets WHERE owner_id = #{ownerId} AND owner_type = #{role} FOR UPDATE")
    WalletAccount lockOwner(@Param("ownerId") long ownerId, @Param("role") String role);

    @Select("SELECT * FROM virtual_wallets WHERE id = #{id} FOR UPDATE")
    WalletAccount lockId(long id);

    @Select("SELECT id FROM virtual_wallets WHERE used_overdraft > 0 ORDER BY id")
    List<Long> borrowers();
}
