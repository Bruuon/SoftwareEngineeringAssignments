package elm.account.controller;

import elm.account.entity.AddressBook;
import elm.account.service.AddressBookService;
import elm.api.client.AccountClient;
import elm.api.dto.AddressSnapshotDTO;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InternalAddressController implements AccountClient {

    private final AddressBookService addresses;

    @Override
    public AddressSnapshotDTO address(Long addressId) {
        AddressBook address = addresses.getById(addressId);
        return new AddressSnapshotDTO(
                address.getConsignee(),
                address.getPhone(),
                address.getRegion(),
                address.getAddressDetail());
    }
}
