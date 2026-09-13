package elm.coupon.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import elm.coupon.entity.Coupon;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CouponMapper extends BaseMapper<Coupon> {
}
