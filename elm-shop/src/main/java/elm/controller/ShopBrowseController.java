package elm.controller;

import elm.common.PageResult;
import elm.common.Result;
import elm.dto.ShopListItemDTO;
import elm.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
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
     *
     * status 可选，按经营状态筛选：
     * 0-休息中 1-营业中 2-临时闭店
     * 不传返回全部可见店铺（审核通过 + 平台启用 + 未关店）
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
}