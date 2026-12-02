package elm.shop.dto;

import elm.shop.entity.Dish;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class ProductResponseDTO {

    private Long id;

    private Long categoryId;

    private String name;

    private BigDecimal price;

    private Integer stock;

    private String image;

    private String description;

    private Integer status;

    private List<ProductFlavorDTO> flavors;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public static ProductResponseDTO from(Dish dish) {
        ProductResponseDTO dto = new ProductResponseDTO();
        dto.setId(dish.getId());
        dto.setCategoryId(dish.getCategoryId());
        dto.setName(dish.getName());
        dto.setPrice(dish.getPrice());
        dto.setStock(dish.getStock());
        dto.setImage(dish.getImage());
        dto.setDescription(dish.getDescription());
        dto.setStatus(dish.getStatus());
        dto.setCreatedAt(dish.getCreatedAt());
        dto.setUpdatedAt(dish.getUpdatedAt());
        return dto;
    }
}
