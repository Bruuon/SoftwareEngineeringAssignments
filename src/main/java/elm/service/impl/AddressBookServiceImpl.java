package elm.service.impl;

import elm.dto.AddressBookDTO;
import elm.entity.AddressBook;
import elm.mapper.AddressBookMapper;
import elm.service.AddressBookService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 收货地址服务实现。红灯阶段，方法体待实现。
 */
@Service
public class AddressBookServiceImpl implements AddressBookService {

    @Autowired
    private AddressBookMapper addressBookMapper;

    @Override
    public AddressBook create(AddressBookDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public List<AddressBook> listByCurrentUser() {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public AddressBook getById(Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void update(Long id, AddressBookDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void remove(Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    @Override
    public void setDefault(Long id) {
        throw new UnsupportedOperationException("待实现");
    }
}
