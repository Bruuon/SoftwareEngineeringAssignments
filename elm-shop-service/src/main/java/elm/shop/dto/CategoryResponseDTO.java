package elm.shop.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CategoryResponseDTO {

    private Long id;

    private Integer type;

    private String name;

    private Integer sort;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
