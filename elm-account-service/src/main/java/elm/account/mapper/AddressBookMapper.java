package elm.account.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.account.entity.AddressBook;

import org.apache.ibatis.annotations.Mapper;

/** 收货地址数据访问 */
@Mapper
public interface AddressBookMapper extends BaseMapper<AddressBook> {}
