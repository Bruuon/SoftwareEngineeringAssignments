package elm.controller;

import elm.common.PageResult;
import elm.common.Result;
import elm.dto.ShopListItemDTO;
import elm.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shops")
public class ShopBrowseController {

    @Autowired
    private ShopService shopService;

    /**
     * 顾客浏览店铺列表
     * GET /api/v1/shops?status=&page=1&pageSize=10
     */
    @GetMapping
    public ResponseEntity<Result<PageResult<ShopListItemDTO>>> list(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(
                Result.success(shopService.listAvailableShops(status, page, pageSize))
        );
    }

    /**
     * 顾客查看店铺详情
     * GET /api/v1/shops/{shopId}
     *
     * 仅返回顾客可见的字段，且校验店铺处于可展示状态
     * （审核通过 + 平台启用 + 未关店）
     */
    @GetMapping("/{shopId}")
    public ResponseEntity<Result<ShopListItemDTO>> get(@PathVariable Long shopId) {
        return ResponseEntity.ok(
                Result.success(shopService.getCustomerShopDetail(shopId))
        );
    }
}