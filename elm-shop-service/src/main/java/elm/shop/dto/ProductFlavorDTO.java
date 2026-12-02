package elm.shop.dto;

import elm.shop.entity.DishFlavor;

import lombok.Data;

@Data
public class ProductFlavorDTO {

    private Long id;

    private String name;

    private String value;

    public static ProductFlavorDTO from(DishFlavor flavor) {
        ProductFlavorDTO dto = new ProductFlavorDTO();
        dto.setId(flavor.getId());
        dto.setName(flavor.getName());
        dto.setValue(flavor.getValue());
        return dto;
    }
}
