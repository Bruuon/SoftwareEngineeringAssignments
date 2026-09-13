package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.dto.CategoryResponseDTO;
import elm.dto.CreateCategoryDTO;
import elm.service.CategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
public class CategoryController {

    @Autowired
    private CategoryService categoryService;

    @GetMapping("/api/v1/shops/{shopId}/categories")
    public ResponseEntity<Result<List<CategoryResponseDTO>>> listByShopId(
            @PathVariable Long shopId,
            @RequestParam Integer type) {

        return ResponseEntity.ok(
                categoryService.listByShopId(shopId, type)
        );
    }

    @PostMapping("/api/v1/merchant/shops/{shopId}/categories")
    public ResponseEntity<Result<CategoryResponseDTO>> create(
            @PathVariable Long shopId,
            @RequestBody CreateCategoryDTO dto) {

        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.create(loginUser.getId(), shopId, dto));
    }
}
