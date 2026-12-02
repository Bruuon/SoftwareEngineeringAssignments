package elm.account.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.account.entity.User;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {}
