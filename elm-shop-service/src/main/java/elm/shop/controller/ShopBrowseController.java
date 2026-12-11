package elm.shop.controller;

import elm.common.PageResult;
import elm.common.Result;
import elm.shop.dto.ShopListItemDTO;
import elm.shop.dto.ShopMapPointDTO;
import elm.shop.service.ShopCatalog;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/shops")
@RequiredArgsConstructor
public class ShopBrowseController {

    private final ShopCatalog catalog;

    /**
     * 顾客浏览与搜索店铺列表
     * GET /api/v1/shops?status=&keyword=&page=1&pageSize=10
     */
    @GetMapping
    public ResponseEntity<Result<PageResult<ShopListItemDTO>>> list(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(
                Result.success(catalog.listAvailableShops(status, keyword, page, pageSize)));
    }

    @GetMapping("/map")
    public ResponseEntity<Result<List<ShopMapPointDTO>>> mapPoints() {
        return ResponseEntity.ok(Result.success(catalog.listMapPoints()));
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
        return ResponseEntity.ok(Result.success(catalog.getCustomerShopDetail(shopId)));
    }
}
