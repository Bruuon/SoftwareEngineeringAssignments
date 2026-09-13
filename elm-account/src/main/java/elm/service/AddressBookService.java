package elm.service;

import elm.dto.AddressBookDTO;
import elm.entity.AddressBook;

import java.util.List;

/**
 * 收货地址服务。
 *
 * 作业 §四 六个模块里没有单列地址模块，但 orders 表的
 * consignee / phone / region / addressDetail 四个快照字段均为 NOT NULL，
 * 没有地址簿就无法下单，故并入 M6 订单模块一并实现。
 *
 * 所有方法的用户身份均取自 BaseContext，且都要校验属主。
 */
public interface AddressBookService {

    /**
     * 新增地址。isDefault 为 1 时自动取消原默认地址。
     */
    AddressBook create(AddressBookDTO dto);

    /**
     * 查询当前用户的全部地址，默认地址排在最前。
     */
    List<AddressBook> listByCurrentUser();

    /**
     * 按 id 查地址。不存在抛 NotFoundException，非本人抛 ForbiddenException。
     * M6 下单时用它取地址快照。
     */
    AddressBook getById(Long id);

    /**
     * 修改地址。只能改自己的。
     */
    void update(Long id, AddressBookDTO dto);

    /**
     * 删除地址。只能删自己的。删除的若是默认地址，
     * 系统自动把剩余地址中最新的一条设为默认。
     */
    void remove(Long id);

    /**
     * 设为默认地址，原默认地址取消标记。每个用户至多一条默认地址。
     */
    void setDefault(Long id);
}
