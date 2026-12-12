package elm.trade.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface OrderCompletedOutboxMapper {

    @Insert("""
            INSERT INTO order_completed_outbox (order_no, user_id, amount_cents, completed_at)
            VALUES (#{orderNo}, #{userId}, #{amountCents}, #{completedAt})
            """)
    void enqueue(
            @Param("orderNo") String orderNo,
            @Param("userId") long userId,
            @Param("amountCents") long amountCents,
            @Param("completedAt") LocalDateTime completedAt);

    @Select("SELECT id FROM order_completed_outbox ORDER BY id LIMIT 100")
    List<Long> listPendingIds();

    @Select("""
            SELECT id, order_no, user_id, amount_cents, completed_at
            FROM order_completed_outbox WHERE id = #{id} FOR UPDATE
            """)
    OrderCompletedOutboxRow findForUpdate(@Param("id") long id);

    @Delete("DELETE FROM order_completed_outbox WHERE id = #{id}")
    void delete(@Param("id") long id);
}
