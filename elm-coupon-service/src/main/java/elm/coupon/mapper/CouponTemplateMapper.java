package elm.coupon.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.coupon.entity.CouponTemplate;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CouponTemplateMapper extends BaseMapper<CouponTemplate> {

    // 同一模板的发券事务依次检查余量、限领和重复请求。
    @Select("SELECT * FROM coupon_templates WHERE id = #{id} FOR UPDATE")
    CouponTemplate lockForGrant(@Param("id") Long id);

    /**
     * 原子扣减库存。WHERE 里带 remaining_stock > 0 和 status = 生效中， 数据库层面保证并发下不会扣成负数——这是「绝不超发」的全部实现。
     *
     * @return 受影响行数：1 扣减成功，0 已抢完或模板不可发
     */
    @Update(
            "UPDATE coupon_templates SET remaining_stock = remaining_stock - 1 "
                    + "WHERE id = #{id} AND remaining_stock > 0 AND status = 1")
    int decrementStock(@Param("id") Long id);
}
