package elm.account.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import elm.account.entity.AddressBook;
import elm.account.service.AddressBookService;

import org.junit.jupiter.api.Test;

class InternalAddressControllerTest {

    @Test
    void copiesDeliveryDetailsIntoSnapshot() {
        AddressBookService addresses = mock(AddressBookService.class);
        AddressBook row = new AddressBook();
        row.setPhone("13900000001");
        row.setAddressDetail("一号楼");
        when(addresses.getById(3L)).thenReturn(row);
        var snapshot = new InternalAddressController(addresses).address(3L);
        assertThat(snapshot.getPhone()).isEqualTo(row.getPhone());
        assertThat(snapshot.getAddressDetail()).isEqualTo(row.getAddressDetail());
    }
}
