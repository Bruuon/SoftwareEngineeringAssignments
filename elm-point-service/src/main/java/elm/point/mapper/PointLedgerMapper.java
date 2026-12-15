package elm.point.mapper;

import elm.point.domain.PointLot;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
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

    @Select("SELECT id, cache_version FROM point_accounts WHERE user_id = #{userId}")
    PointAccountRow findCacheVersion(@Param("userId") long userId);

    @Update("UPDATE point_accounts SET cache_version = #{version} WHERE id = #{id}")
    void updateCacheVersion(@Param("id") long id, @Param("version") String version);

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
                (tx_no, biz_no, user_id, tx_type, source_type, points, balance_after, discount_cents, created_at)
            VALUES (#{txNo}, #{bizNo}, #{userId}, #{type}, #{sourceType}, #{points}, #{balance}, #{discountCents}, #{now})
            """)
    void insertTransaction(
            @Param("txNo") String txNo,
            @Param("bizNo") String bizNo,
            @Param("userId") long userId,
            @Param("type") String type,
            @Param("sourceType") String sourceType,
            @Param("points") int points,
            @Param("balance") int balance,
            @Param("discountCents") long discountCents,
            @Param("now") LocalDateTime now);

    @Select("SELECT user_id FROM point_transactions WHERE biz_no = #{bizNo} AND tx_type = 'EARN'")
    Long findEarnOwner(@Param("bizNo") String bizNo);

    @Select("""
            SELECT points FROM point_transactions
            WHERE biz_no = #{bizNo} AND tx_type = 'EARN' AND user_id = #{userId}
            """)
    Integer findEarnPoints(@Param("bizNo") String bizNo, @Param("userId") long userId);

    @Select("""
            SELECT id FROM point_lots
            WHERE id > #{afterId} AND remaining > 0 AND expires_at <= #{cutoff}
            ORDER BY id LIMIT #{limit}
            """)
    List<Long> listDueLotIds(
            @Param("cutoff") LocalDateTime cutoff, @Param("afterId") long afterId, @Param("limit") int limit);

    @Select("""
            SELECT a.user_id FROM point_lots l JOIN point_accounts a ON a.id = l.account_id
            WHERE l.id = #{lotId}
            """)
    Long findLotOwner(@Param("lotId") long lotId);

    @Results(id = "pointLot")
    @ConstructorArgs({
        @Arg(column = "id", javaType = Long.class),
        @Arg(column = "source_type", javaType = String.class),
        @Arg(column = "source_no", javaType = String.class),
        @Arg(column = "points", javaType = int.class),
        @Arg(column = "remaining", javaType = int.class),
        @Arg(column = "expires_at", javaType = LocalDateTime.class)
    })
    @Select("""
            SELECT id, source_type, source_no, points, remaining, expires_at
            FROM point_lots WHERE id = #{lotId} AND account_id = #{accountId}
              AND remaining > 0 AND expires_at <= #{cutoff} FOR UPDATE
            """)
    PointLot lockDueLot(@Param("lotId") long lotId, @Param("accountId") long accountId,
            @Param("cutoff") LocalDateTime cutoff);

    @ResultMap("pointLot")
    @Select("""
            SELECT id, source_type, source_no, points, remaining, expires_at
            FROM point_lots WHERE account_id = #{accountId} AND remaining > 0 AND expires_at > #{now}
            ORDER BY expires_at, id FOR UPDATE
            """)
    List<PointLot> lockSpendableLots(@Param("accountId") long accountId, @Param("now") LocalDateTime now);

    @ResultMap("pointLot")
    @Select("""
            SELECT id, source_type, source_no, points, remaining, expires_at
            FROM point_lots WHERE id = #{lotId} AND account_id = #{accountId} FOR UPDATE
            """)
    PointLot lockLot(@Param("lotId") long lotId, @Param("accountId") long accountId);

    @Update("UPDATE point_lots SET remaining = #{remaining} WHERE id = #{lotId}")
    void updateRemaining(@Param("lotId") long lotId, @Param("remaining") int remaining);

    @Update("""
            UPDATE point_accounts SET balance = #{balance}, total_spent = total_spent + #{points}
            WHERE id = #{accountId}
            """)
    void updateSpent(@Param("accountId") long accountId, @Param("balance") int balance, @Param("points") int points);

    @Update("UPDATE point_lots SET remaining = 0 WHERE id = #{lotId}")
    void clearRemaining(@Param("lotId") long lotId);

    @Update("UPDATE point_accounts SET balance = #{balance} WHERE id = #{accountId}")
    void updateBalance(@Param("accountId") long accountId, @Param("balance") int balance);

    @Select("""
            SELECT COALESCE(SUM(l.remaining), 0)
            FROM point_accounts a JOIN point_lots l ON l.account_id = a.id
            WHERE a.user_id = #{userId} AND l.remaining > 0 AND l.expires_at > #{now}
            """)
    long availablePoints(@Param("userId") long userId, @Param("now") LocalDateTime now);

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
