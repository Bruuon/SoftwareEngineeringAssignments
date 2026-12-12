package elm.point.mapper;

import elm.point.domain.PointAllocation;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PointSpendMapper {

    @Select("""
            SELECT id, user_id, points, discount_cents FROM point_transactions
            WHERE biz_no = #{bizNo} AND tx_type = 'SPEND'
            """)
    PointSpendRow findSpend(@Param("bizNo") String bizNo);

    @Select("""
            SELECT id FROM point_transactions
            WHERE biz_no = #{bizNo} AND tx_type = 'REFUND'
            FOR UPDATE
            """)
    Long findRefundId(@Param("bizNo") String bizNo);

    @Insert("""
            INSERT INTO point_spend_allocations (tx_id, lot_id, points, expires_at)
            VALUES (#{txId}, #{allocation.lotId}, #{allocation.points}, #{allocation.expiresAt})
            """)
    void insertAllocation(@Param("txId") long txId, @Param("allocation") PointAllocation allocation);

    @ConstructorArgs({
        @Arg(column = "lot_id", javaType = Long.class),
        @Arg(column = "points", javaType = int.class),
        @Arg(column = "expires_at", javaType = LocalDateTime.class)
    })
    @Select("""
            SELECT lot_id, points, expires_at FROM point_spend_allocations
            WHERE tx_id = #{txId} AND expires_at > #{now}
            ORDER BY lot_id
            """)
    List<PointAllocation> listReturnableAllocations(
            @Param("txId") long txId, @Param("now") LocalDateTime now);
}
