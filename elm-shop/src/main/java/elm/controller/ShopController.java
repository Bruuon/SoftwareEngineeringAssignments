package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.dto.ShopCreateDTO;
import elm.dto.ShopUpdateDTO;
import elm.dto.ShopResponseDTO;
import elm.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/merchant/shops")
public class ShopController {

    @Autowired
    private ShopService shopService;

    /**
     * 商家创建店铺
     * POST /api/v1/merchant/shops → 201 Created
     */
    @PostMapping
    public ResponseEntity<Result<Long>> createShop(@RequestBody ShopCreateDTO dto) {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        Long shopId = shopService.createShop(dto, loginUser.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.success(shopId, "店铺创建成功，等待审核"));
    }

    /**
     * 商家修改店铺
     * PATCH /api/v1/merchant/shops/{shopId}
     */
    @PatchMapping("/{shopId}")
    public ResponseEntity<Result<Object>> updateShop(
            @PathVariable Long shopId,
            @RequestBody ShopUpdateDTO dto) {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        shopService.updateShop(dto, shopId, loginUser.getId());
        return ResponseEntity.ok(Result.success(null, "修改成功"));
    }

    /**
     * 商家店铺列表
     * GET /api/v1/merchant/shops
     */
    @GetMapping
    public ResponseEntity<Result<List<ShopResponseDTO>>> getShopList() {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        List<ShopResponseDTO> list = shopService.getShopList(loginUser.getId());
        return ResponseEntity.ok(Result.success(list));
    }

    /**
     * 临时闭店
     * POST /api/v1/merchant/shops/{shopId}/close
     */
    @PostMapping("/{shopId}/close")
    public ResponseEntity<Result<Object>> closeShop(@PathVariable Long shopId) {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        shopService.closeShop(shopId, loginUser.getId());
        return ResponseEntity.ok(Result.success(null, "已临时闭店"));
    }

    /**
     * 恢复营业
     * POST /api/v1/merchant/shops/{shopId}/open
     */
    @PostMapping("/{shopId}/open")
    public ResponseEntity<Result<Object>> openShop(@PathVariable Long shopId) {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        shopService.openShop(shopId, loginUser.getId());
        return ResponseEntity.ok(Result.success(null, "已恢复营业"));
    }
}