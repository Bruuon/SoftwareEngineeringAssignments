package elm.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import elm.entity.Category;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CategoryMapper extends BaseMapper<Category> {
}
