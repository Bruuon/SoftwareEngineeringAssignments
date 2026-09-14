package elm.dto;

import lombok.Data;

/**
 * 顾客端店铺列表项。
 * 由 M5/M6 补的编译占位：字段按 ShopServiceTest 的断言给出，M2 负责人接手后可增补。
 */
@Data
public class ShopListItemDTO {

    private Long id;

    private String shopName;

    private String address;

    private String logo;

    /** 见 ShopStatus：0休息中，1营业中，2临时闭店，3已关店 */
    private Integer businessStatus;
}
