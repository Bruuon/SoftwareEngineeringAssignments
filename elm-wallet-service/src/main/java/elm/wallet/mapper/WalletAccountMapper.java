package elm.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.wallet.entity.WalletAccount;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Set;

@Mapper
public interface WalletAccountMapper extends BaseMapper<WalletAccount> {

    @Select("SELECT id, ledger_version FROM virtual_wallets WHERE owner_id = #{ownerId} AND owner_type = #{role}")
    WalletAccount findLedgerVersion(@Param("ownerId") long ownerId, @Param("role") String role);

    @Update("""
            <script>
            UPDATE virtual_wallets SET ledger_version = #{version} WHERE id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    void updateLedgerVersion(@Param("ids") Set<Long> ids, @Param("version") String version);

    @Select("SELECT id FROM virtual_wallets WHERE owner_id = #{ownerId} AND owner_type = #{role}")
    Long findOwnerId(@Param("ownerId") long ownerId, @Param("role") String role);

    @Insert(
            """
            INSERT INTO virtual_wallets (owner_id, owner_type)
            VALUES (#{ownerId}, #{role})
            ON DUPLICATE KEY UPDATE owner_type = VALUES(owner_type)
            """)
    void ensureOwner(@Param("ownerId") long ownerId, @Param("role") String role);

    @Select(
            "SELECT * FROM virtual_wallets WHERE owner_id = #{ownerId} AND owner_type = #{role} FOR"
                    + " UPDATE")
    WalletAccount lockOwner(@Param("ownerId") long ownerId, @Param("role") String role);

    @Select("SELECT * FROM virtual_wallets WHERE id = #{id} FOR UPDATE")
    WalletAccount lockId(long id);

    @Select("SELECT id FROM virtual_wallets WHERE used_overdraft > 0 ORDER BY id")
    List<Long> borrowers();
}
