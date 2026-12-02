package elm.shop.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class CreateProductDTO {

    private Long categoryId;

    private String name;

    private BigDecimal price;

    private Integer stock;

    private String image;

    private String description;

    private Integer status;

    private List<ProductFlavorDTO> flavors;
}
