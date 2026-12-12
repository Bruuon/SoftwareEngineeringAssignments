package elm.point.controller;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.Result;
import elm.point.dto.PointRedemptionRequest;
import elm.point.service.PointMallService;
import elm.point.vo.PointGoodsVO;
import elm.point.vo.PointRedemptionVO;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/points/mall")
@RequiredArgsConstructor
public class PointMallController {

    private final PointMallService mall;

    @GetMapping("/goods")
    public Result<List<PointGoodsVO>> goods() {
        return Result.success(mall.listGoods());
    }

    @PostMapping("/redemptions")
    public Result<PointRedemptionVO> redeem(@RequestBody PointRedemptionRequest request) {
        return Result.success(mall.redeem(request));
    }

    @GetMapping("/redemptions")
    public Result<PageResult<PointRedemptionVO>> redemptions(PageQuery query) {
        return Result.success(mall.listMine(query));
    }
}
