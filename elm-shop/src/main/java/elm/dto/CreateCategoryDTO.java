package elm.dto;

import lombok.Data;

@Data
public class CreateCategoryDTO {

    private Integer type;

    private String name;

    private Integer sort;
}
