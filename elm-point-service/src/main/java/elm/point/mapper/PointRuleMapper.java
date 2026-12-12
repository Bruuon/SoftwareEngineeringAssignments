package elm.point.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;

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

    @Select("""
            SELECT fixed_points, valid_days FROM point_rules
            WHERE rule_type = 'EARN' AND channel = 'ACTIVITY' AND earn_type = 'FIXED'
              AND enabled = TRUE AND fixed_points > 0 AND valid_days > 0
              AND (effective_from IS NULL OR effective_from <= #{day})
              AND (effective_to IS NULL OR effective_to >= #{day})
            ORDER BY effective_from DESC, id DESC LIMIT 1
            """)
    OrderEarnRuleRow findSignInRule(@Param("day") LocalDate day);

    @Select("""
            SELECT points_per_yuan, max_deduct_ratio, min_order_amount
            FROM point_rules
            WHERE rule_type = 'DEDUCT' AND channel = 'ORDER' AND enabled = TRUE
              AND (effective_from IS NULL OR effective_from <= #{day})
              AND (effective_to IS NULL OR effective_to >= #{day})
            ORDER BY effective_from DESC, id DESC
            LIMIT 1
            """)
    PointDeductionRuleRow findOrderDeductionRule(@Param("day") LocalDate day);

    @Select("""
            SELECT id, rule_type, channel, name, earn_type, ratio, fixed_points, valid_days,
                   min_order_amount, points_per_yuan, max_deduct_ratio, effective_from, effective_to, enabled
            FROM point_rules ORDER BY id DESC
            """)
    List<PointRuleRow> listRules();

    @Options(useGeneratedKeys = true, keyProperty = "id")
    @Insert("""
            INSERT INTO point_rules (
                rule_type, channel, name, earn_type, ratio, fixed_points, valid_days, min_order_amount,
                points_per_yuan, max_deduct_ratio, effective_from, effective_to, enabled)
            VALUES (
                #{ruleType}, #{channel}, #{name}, #{earnType}, #{ratio}, #{fixedPoints}, #{validDays},
                #{minOrderAmount}, #{pointsPerYuan}, #{maxDeductRatio}, #{effectiveFrom}, #{effectiveTo}, #{enabled})
            """)
    void insertRule(PointRuleRow rule);

    @Select("SELECT id FROM point_rules WHERE id = #{id} FOR UPDATE")
    Long lockRuleId(@Param("id") long id);

    @Update("""
            UPDATE point_rules SET rule_type = #{ruleType}, channel = #{channel}, name = #{name},
                earn_type = #{earnType}, ratio = #{ratio}, fixed_points = #{fixedPoints},
                valid_days = #{validDays}, min_order_amount = #{minOrderAmount}, points_per_yuan = #{pointsPerYuan},
                max_deduct_ratio = #{maxDeductRatio}, effective_from = #{effectiveFrom},
                effective_to = #{effectiveTo}, enabled = #{enabled}
            WHERE id = #{id}
            """)
    void updateRule(PointRuleRow rule);

    @Update("UPDATE point_rules SET enabled = #{enabled} WHERE id = #{id}")
    void updateRuleEnabled(@Param("id") long id, @Param("enabled") boolean enabled);
}
