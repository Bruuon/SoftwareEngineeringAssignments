package elm.point.mapper;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PointMallMapper {

    String GOODS_COLUMNS = "id, name, description, points_price, stock, pickup_location";
    String REDEMPTION_COLUMNS = "redemption_no, user_id, request_id, goods_id, goods_name, points, pickup_location, created_at";

    @Select("SELECT " + GOODS_COLUMNS
            + " FROM point_goods WHERE enabled = TRUE AND pickup_location IS NOT NULL ORDER BY id")
    List<GoodsRow> listGoods();

    @Select("SELECT " + GOODS_COLUMNS + " FROM point_goods"
            + " WHERE id = #{id} AND enabled = TRUE AND pickup_location IS NOT NULL FOR UPDATE")
    GoodsRow lockGoods(@Param("id") long id);

    @Update("UPDATE point_goods SET stock = stock - 1 WHERE id = #{id}")
    void deductStock(@Param("id") long id);

    @Select("SELECT " + REDEMPTION_COLUMNS
            + " FROM point_redemptions WHERE user_id = #{userId} AND request_id = #{requestId}")
    RedemptionRow findByRequest(@Param("userId") long userId, @Param("requestId") String requestId);

    @Insert("""
            INSERT INTO point_redemptions (
                redemption_no, user_id, request_id, goods_id, goods_name, points, pickup_location, created_at)
            VALUES (#{redemptionNo}, #{userId}, #{requestId}, #{goodsId}, #{goodsName}, #{points},
                    #{pickupLocation}, #{createdAt})
            """)
    void insertRedemption(RedemptionRow redemption);

    @Select("SELECT COUNT(*) FROM point_redemptions WHERE user_id = #{userId}")
    long countRedemptions(@Param("userId") long userId);

    @Select("SELECT " + REDEMPTION_COLUMNS + " FROM point_redemptions WHERE user_id = #{userId}"
            + " ORDER BY created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<RedemptionRow> pageRedemptions(
            @Param("userId") long userId, @Param("limit") int limit, @Param("offset") long offset);

    @Data
    class GoodsRow {
        private long id;
        private String name;
        private String description;
        private int pointsPrice;
        private int stock;
        private String pickupLocation;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    class RedemptionRow {
        private String redemptionNo;
        private long userId;
        private String requestId;
        private long goodsId;
        private String goodsName;
        private int points;
        private String pickupLocation;
        private LocalDateTime createdAt;
    }
}
