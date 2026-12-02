package elm.account.vo;

import com.fasterxml.jackson.annotation.JsonProperty;

import elm.account.entity.AddressBook;

import java.time.LocalDateTime;

public record AddressBookVO(
        Long id,
        Long userId,
        String consignee,
        String phone,
        String region,
        String addressDetail,
        String label,
        @JsonProperty("isDefault") Integer defaultAddress,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static AddressBookVO from(AddressBook address) {
        return new AddressBookVO(
                address.getId(),
                address.getUserId(),
                address.getConsignee(),
                address.getPhone(),
                address.getRegion(),
                address.getAddressDetail(),
                address.getLabel(),
                address.getDefaultAddress(),
                address.getCreatedAt(),
                address.getUpdatedAt());
    }
}
