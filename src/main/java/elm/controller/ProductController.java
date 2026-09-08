package elm.controller;

import elm.common.BaseContext;
import elm.common.PageQuery;
import elm.common.Result;
import elm.dto.CreateProductDTO;
import elm.dto.ProductResponseDTO;
import elm.dto.UpdateProductDTO;
import elm.service.DishService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import elm.common.PageResult;

@RestController
public class ProductController {

    @Autowired
    private DishService dishService;

    @GetMapping("/api/v1/shops/{shopId}/products")
    public ResponseEntity<Result<PageResult<ProductResponseDTO>>> listProducts(
            @PathVariable Long shopId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {

        return ResponseEntity.ok(
                dishService.listProducts(
                        shopId,
                        categoryId,
                        new PageQuery(page, pageSize)
                )
        );
    }

    @GetMapping("/api/v1/products/{productId}")
    public ResponseEntity<Result<ProductResponseDTO>> getProduct(@PathVariable Long productId) {
        return ResponseEntity.ok(dishService.getProduct(productId));
    }

    @PostMapping("/api/v1/merchant/shops/{shopId}/products")
    public ResponseEntity<Result<ProductResponseDTO>> createProduct(
            @PathVariable Long shopId,
            @RequestBody CreateProductDTO dto) {
        Long merchantId = BaseContext.getCurrentId();
        return ResponseEntity.status(HttpStatus.CREATED).body(dishService.createProduct(merchantId, shopId, dto));
    }

    @PatchMapping("/api/v1/merchant/products/{productId}")
    public ResponseEntity<Result<ProductResponseDTO>> updateProduct(
            @PathVariable Long productId,
            @RequestBody UpdateProductDTO dto) {
        Long merchantId = BaseContext.getCurrentId();
        return ResponseEntity.ok(dishService.updateProduct(merchantId, productId, dto));
    }
}
