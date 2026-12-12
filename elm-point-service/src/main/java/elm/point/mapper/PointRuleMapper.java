package elm.point.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

@Mapper
public interface PointRuleMapper {

    @Select("""
            SELECT earn_type, ratio, fixed_points, valid_days, min_order_amount
            FROM point_rules
            WHERE rule_type = 'EARN' AND channel = 'ORDER' AND enabled = TRUE
              AND (effective_from IS NULL OR effective_from <= #{day})
              AND (effective_to IS NULL OR effective_to >= #{day})
            ORDER BY effective_from DESC, id DESC
            LIMIT 1
            """)
    OrderEarnRuleRow findOrderEarnRule(@Param("day") LocalDate day);
}
