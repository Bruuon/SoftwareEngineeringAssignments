package elm.point.mapper;

import elm.point.domain.PointLot;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PointLedgerMapper {

    @Insert("""
            INSERT INTO point_accounts (user_id) VALUES (#{userId})
            ON DUPLICATE KEY UPDATE user_id = #{userId}
            """)
    void ensureAccount(@Param("userId") long userId);

    @Select("SELECT id, balance FROM point_accounts WHERE user_id = #{userId} FOR UPDATE")
    PointAccountRow lockAccount(@Param("userId") long userId);

    @Update("""
            UPDATE point_accounts SET balance = #{balance}, total_earned = total_earned + #{points}
            WHERE id = #{id}
            """)
    void updateEarned(
            @Param("id") long id, @Param("balance") int balance, @Param("points") int points);

    @Insert("""
            INSERT INTO point_lots (account_id, source_type, source_no, points, remaining, expires_at)
            VALUES (#{accountId}, #{lot.sourceType}, #{lot.sourceNo}, #{lot.points},
                    #{lot.remaining}, #{lot.expiresAt})
            """)
    void insertLot(@Param("accountId") long accountId, @Param("lot") PointLot lot);

    @Insert("""
            INSERT INTO point_transactions
                (tx_no, biz_no, user_id, tx_type, source_type, points, balance_after, created_at)
            VALUES (#{txNo}, #{bizNo}, #{userId}, 'EARN', #{sourceType}, #{points}, #{balance}, #{now})
            """)
    void insertEarn(
            @Param("txNo") String txNo,
            @Param("bizNo") String bizNo,
            @Param("userId") long userId,
            @Param("sourceType") String sourceType,
            @Param("points") int points,
            @Param("balance") int balance,
            @Param("now") LocalDateTime now);

    @Select("SELECT COUNT(*) FROM point_transactions WHERE user_id = #{userId}")
    long countTransactions(@Param("userId") long userId);

    @Select("""
            SELECT tx_no, biz_no, tx_type, source_type, points, balance_after, remark, created_at
            FROM point_transactions WHERE user_id = #{userId}
            ORDER BY created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}
            """)
    List<PointTransactionRow> pageTransactions(
            @Param("userId") long userId, @Param("limit") int limit, @Param("offset") long offset);
}
