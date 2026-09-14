package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.PageResult;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.dto.CreateSetmealDTO;
import elm.dto.SetmealResponseDTO;
import elm.dto.UpdateSetmealDTO;
import elm.service.SetmealService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 套餐接口，路径风格与商品保持一致：
 *
 *   GET    /api/v1/shops/{shopId}/setmeals            列表（顾客只见上架，商家见本店全部）
 *   GET    /api/v1/setmeals/{id}                      详情（含菜品）
 *   POST   /api/v1/merchant/shops/{shopId}/setmeals   新建
 *   PATCH  /api/v1/merchant/setmeals/{id}             修改（含上下架）
 *   DELETE /api/v1/merchant/setmeals/{id}             删除（逻辑）
 */
@RestController
public class SetmealController {

    @Autowired
    private SetmealService setmealService;

    @GetMapping("/api/v1/shops/{shopId}/setmeals")
    public ResponseEntity<Result<PageResult<SetmealResponseDTO>>> list(
            @PathVariable Long shopId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        throw new UnsupportedOperationException("待实现");
    }

    @GetMapping("/api/v1/setmeals/{id}")
    public ResponseEntity<Result<SetmealResponseDTO>> get(@PathVariable Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    @PostMapping("/api/v1/merchant/shops/{shopId}/setmeals")
    public ResponseEntity<Result<SetmealResponseDTO>> create(@PathVariable Long shopId,
                                                             @RequestBody CreateSetmealDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @PatchMapping("/api/v1/merchant/setmeals/{id}")
    public ResponseEntity<Result<SetmealResponseDTO>> update(@PathVariable Long id,
                                                             @RequestBody UpdateSetmealDTO dto) {
        throw new UnsupportedOperationException("待实现");
    }

    @DeleteMapping("/api/v1/merchant/setmeals/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        throw new UnsupportedOperationException("待实现");
    }

    private static LoginUser requireMerchant() {
        LoginUser user = BaseContext.getCurrentUser();
        if (user == null || user.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可管理套餐");
        }
        return user;
    }
}
