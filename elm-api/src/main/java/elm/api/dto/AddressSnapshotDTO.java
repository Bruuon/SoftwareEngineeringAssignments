package elm.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AddressSnapshotDTO {
    private String consignee;
    private String phone;
    private String region;
    private String addressDetail;
}
